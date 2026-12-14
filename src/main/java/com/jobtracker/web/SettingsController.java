package com.jobtracker.web;

import com.jobtracker.domain.User;
import com.jobtracker.security.CurrentUser;
import com.jobtracker.service.*;
import com.jobtracker.service.SettingsService.PrefsReq;
import com.jobtracker.service.SettingsService.ProfileReq;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.util.List;
import java.util.Map;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class SettingsController {
    private final SettingsService settings; private final MfaService mfa;
    public SettingsController(SettingsService settings, MfaService mfa) { this.settings = settings; this.mfa = mfa; }

    record PwReq(String currentPassword, String newPassword, String confirmPassword) {}
    record EmailReq(String newEmail, String password) {}
    record CodeReq(String code) {}
    record ReauthReq(String password, String code) {}
    record DeleteReq(String password, String code, String confirm) {}

    @GetMapping("/me") Map<String, Object> me() { return settings.me(CurrentUser.id()); }
    @PatchMapping("/me") Map<String, Object> patchMe(@RequestBody ProfileReq r) { return settings.updateProfile(CurrentUser.id(), r); }

    @GetMapping("/settings") Map<String, Object> get() { return settings.settings(CurrentUser.id()); }
    @PatchMapping("/settings/preferences") Object prefs(@RequestBody PrefsReq r) { return settings.updatePreferences(CurrentUser.id(), r); }
    @PostMapping("/settings/change-password")
    Map<String, Object> pw(@RequestBody PwReq r) { settings.changePassword(CurrentUser.id(), r.currentPassword(), r.newPassword(), r.confirmPassword()); return Map.of("ok", true); }
    @PostMapping("/settings/email-change")
    Map<String, Object> emailChange(@RequestBody EmailReq r) { settings.requestEmailChange(CurrentUser.id(), r.newEmail(), r.password()); return Map.of("ok", true); }
    @PostMapping("/settings/email-change/confirm")
    Map<String, Object> emailConfirm(@RequestBody CodeReq r) { return settings.confirmEmailChange(CurrentUser.id(), r.code()); }

    @PostMapping("/settings/mfa/setup") Map<String, Object> setup() { return mfa.setup(settings.user(CurrentUser.id())); }
    @PostMapping("/settings/mfa/enable") Map<String, Object> enable(@RequestBody CodeReq r) { return Map.of("recoveryCodes", mfa.enable(settings.user(CurrentUser.id()), r.code())); }
    @PostMapping("/settings/mfa/disable") Map<String, Object> disable(@RequestBody ReauthReq r) { mfa.disable(settings.user(CurrentUser.id()), r.password(), r.code()); return Map.of("ok", true); }
    @PostMapping("/settings/mfa/recovery-codes")
    Map<String, Object> regen(@RequestBody ReauthReq r) { List<String> c = mfa.regenerate(settings.user(CurrentUser.id()), r.password(), r.code()); return Map.of("recoveryCodes", c); }

    @PostMapping("/settings/export")
    ResponseEntity<Map<String, Object>> export() {
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename("jobtracker-export.json").build().toString())
            .contentType(MediaType.APPLICATION_JSON).body(settings.export(CurrentUser.id()));
    }

    @DeleteMapping("/settings/account")
    Map<String, Object> delete(@RequestBody DeleteReq r, HttpServletRequest req) {
        settings.deleteAccount(CurrentUser.id(), r.password(), r.code(), r.confirm());
        HttpSession s = req.getSession(false); if (s != null) s.invalidate();
        SecurityContextHolder.clearContext();
        return Map.of("ok", true);
    }
}
