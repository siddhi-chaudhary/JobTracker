package com.jobtracker.web;

import com.jobtracker.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService auth;
    public AuthController(AuthService auth) { this.auth = auth; }

    record RegisterReq(@NotBlank @Size(max = 120) String fullName, @NotBlank @Email @Size(max = 255) String email,
                       @NotBlank String password, @NotBlank String confirmPassword) {}
    record EmailReq(@NotBlank @Email String email) {}
    record VerifyReq(@NotBlank @Email String email, @NotBlank @Pattern(regexp = "\\d{6}") String code) {}
    record LoginReq(@NotBlank @Email String email, @NotBlank String password) {}
    record MfaReq(@NotBlank String code) {}
    record ResetReq(@NotBlank String token, @NotBlank String newPassword, @NotBlank String confirmPassword) {}

    @PostMapping("/register")
    Map<String, Object> register(@Valid @RequestBody RegisterReq r, HttpServletRequest req) {
        if (!r.password().equals(r.confirmPassword())) throw com.jobtracker.common.ApiException.bad("Passwords do not match");
        return auth.register(r.fullName(), r.email(), r.password(), req.getRemoteAddr());
    }
    @PostMapping("/verify-email")
    Map<String, Object> verify(@Valid @RequestBody VerifyReq r, HttpServletRequest req, HttpServletResponse res) {
        auth.verifySignup(r.email(), r.code(), req, res); return Map.of("ok", true);
    }
    @PostMapping("/resend-otp")
    Map<String, Object> resend(@Valid @RequestBody EmailReq r, HttpServletRequest req) { auth.resend(r.email(), req.getRemoteAddr()); return Map.of("ok", true); }
    @PostMapping("/login")
    Map<String, Object> login(@Valid @RequestBody LoginReq r, HttpServletRequest req, HttpServletResponse res) { return auth.login(r.email(), r.password(), req, res); }
    @PostMapping("/mfa/verify")
    Map<String, Object> mfa(@Valid @RequestBody MfaReq r, HttpServletRequest req, HttpServletResponse res) { auth.verifyMfa(r.code(), req, res); return Map.of("ok", true); }
    @PostMapping("/forgot-password")
    Map<String, Object> forgot(@Valid @RequestBody EmailReq r, HttpServletRequest req) { auth.forgotPassword(r.email(), req.getRemoteAddr()); return Map.of("ok", true); }
    @PostMapping("/reset-password")
    Map<String, Object> reset(@Valid @RequestBody ResetReq r) {
        if (!r.newPassword().equals(r.confirmPassword())) throw com.jobtracker.common.ApiException.bad("Passwords do not match");
        auth.resetPassword(r.token(), r.newPassword()); return Map.of("ok", true);
    }
}
