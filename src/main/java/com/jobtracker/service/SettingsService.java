package com.jobtracker.service;

import com.jobtracker.common.ApiException;
import com.jobtracker.domain.*;
import com.jobtracker.repository.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SettingsService {
    public record ProfileReq(String fullName, String phone, String headline, String location) {}
    public record PrefsReq(String timezone, String preferredRoles, String preferredLocations, String preferredJobTypes, String experienceLevel,
                           Boolean notifyInterviewReminders, Boolean notifyEmailDetections, Integer defaultRangeDays, Boolean onboardingCompleted) {}

    private final UserRepository users; private final UserPreferencesRepository prefs; private final PasswordEncoder encoder; private final AuthService auth;
    private final MfaService mfa; private final GmailService gmail; private final JdbcTemplate jdbc; private final Views views;
    private final JobApplicationRepository apps; private final ApplicationEventRepository events; private final InterviewRepository interviews;
    private final ImportedEmailRepository emails; private final EmailDetectionRepository detections; private final CalendarEventRepository calendar;
    private final GmailIntegrationRepository integrations;

    public SettingsService(UserRepository users, UserPreferencesRepository prefs, PasswordEncoder encoder, AuthService auth, MfaService mfa, GmailService gmail,
                           JdbcTemplate jdbc, Views views, JobApplicationRepository apps, ApplicationEventRepository events, InterviewRepository interviews,
                           ImportedEmailRepository emails, EmailDetectionRepository detections, CalendarEventRepository calendar, GmailIntegrationRepository integrations) {
        this.users = users; this.prefs = prefs; this.encoder = encoder; this.auth = auth; this.mfa = mfa; this.gmail = gmail; this.jdbc = jdbc; this.views = views;
        this.apps = apps; this.events = events; this.interviews = interviews; this.emails = emails; this.detections = detections; this.calendar = calendar; this.integrations = integrations;
    }

    public User user(Long id) { return users.findById(id).orElseThrow(() -> ApiException.notFound("User")); }
    public UserPreferences preferences(Long userId) {
        return prefs.findByUserId(userId).orElseGet(() -> { UserPreferences p = new UserPreferences(); p.setUserId(userId); return prefs.save(p); });
    }

    public Map<String, Object> me(Long id) {
        User u = user(id); UserPreferences p = preferences(id);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", u.getId()); m.put("fullName", u.getFullName()); m.put("email", u.getEmail()); m.put("timezone", p.getTimezone());
        m.put("onboardingCompleted", p.isOnboardingCompleted()); m.put("mfaEnabled", u.isMfaEnabled());
        return m;
    }

    public Map<String, Object> settings(Long id) {
        User u = user(id);
        Map<String, Object> account = new LinkedHashMap<>();
        account.put("fullName", u.getFullName()); account.put("email", u.getEmail()); account.put("createdAt", u.getCreatedAt());
        account.put("status", u.getStatus()); account.put("phone", u.getPhone()); account.put("headline", u.getHeadline()); account.put("location", u.getLocation());
        return Map.of("account", account, "preferences", preferences(id),
            "security", Map.of("mfaEnabled", u.isMfaEnabled(), "recoveryCodesRemaining", mfa.remainingCodes(id)));
    }

    @Transactional
    public Map<String, Object> updateProfile(Long id, ProfileReq r) {
        User u = user(id);
        if (r.fullName() != null) { if (r.fullName().isBlank()) throw ApiException.bad("Name cannot be empty"); u.setFullName(clip(r.fullName().trim(), 120)); }
        if (r.phone() != null) u.setPhone(blankToNull(clip(r.phone().trim(), 30)));
        if (r.headline() != null) u.setHeadline(blankToNull(clip(r.headline().trim(), 160)));
        if (r.location() != null) u.setLocation(blankToNull(clip(r.location().trim(), 120)));
        users.save(u);
        return me(id);
    }

    @Transactional
    public UserPreferences updatePreferences(Long id, PrefsReq r) {
        UserPreferences p = preferences(id);
        if (r.timezone() != null) { ApplicationWorkflowService.safeZone(r.timezone()); p.setTimezone(r.timezone()); }
        if (r.preferredRoles() != null) p.setPreferredRoles(clip(r.preferredRoles(), 500));
        if (r.preferredLocations() != null) p.setPreferredLocations(clip(r.preferredLocations(), 500));
        if (r.preferredJobTypes() != null) p.setPreferredJobTypes(clip(r.preferredJobTypes(), 255));
        if (r.experienceLevel() != null) p.setExperienceLevel(clip(r.experienceLevel(), 40));
        if (r.notifyInterviewReminders() != null) p.setNotifyInterviewReminders(r.notifyInterviewReminders());
        if (r.notifyEmailDetections() != null) p.setNotifyEmailDetections(r.notifyEmailDetections());
        if (r.defaultRangeDays() != null) p.setDefaultRangeDays(Math.max(0, Math.min(r.defaultRangeDays(), 3650)));
        if (r.onboardingCompleted() != null) p.setOnboardingCompleted(r.onboardingCompleted());
        return prefs.save(p);
    }

    @Transactional
    public void changePassword(Long id, String current, String next, String confirm) {
        User u = user(id);
        if (!encoder.matches(current == null ? "" : current, u.getPasswordHash())) throw ApiException.bad("Current password is incorrect");
        if (!Objects.equals(next, confirm)) throw ApiException.bad("New passwords do not match");
        AuthService.validatePassword(next);
        if (encoder.matches(next, u.getPasswordHash())) throw ApiException.bad("New password must differ from the current one");
        u.setPasswordHash(encoder.encode(next)); users.save(u);
    }

    /** E-mail change: new address must be verified with a code sent to it before it replaces the old one. */
    @Transactional
    public void requestEmailChange(Long id, String newEmail, String password) {
        User u = user(id);
        if (!encoder.matches(password == null ? "" : password, u.getPasswordHash())) throw ApiException.bad("Password is incorrect");
        String em = newEmail == null ? "" : newEmail.trim().toLowerCase();
        if (!em.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) throw ApiException.bad("Enter a valid email address");
        if (users.findByEmailIgnoreCase(em).isPresent()) throw ApiException.conflict("That email address is not available");
        auth.issueCode(u, "EMAIL_CHANGE", em);
    }

    @Transactional
    public Map<String, Object> confirmEmailChange(Long id, String code) {
        VerificationCode c = auth.checkCode(id, "EMAIL_CHANGE", code);
        if (users.findByEmailIgnoreCase(c.getNewEmail()).isPresent()) throw ApiException.conflict("That email address is not available");
        User u = user(id); u.setEmail(c.getNewEmail()); users.save(u);
        return me(id);
    }

    /** Machine-readable export of everything the user owns. Secrets (password hash, MFA secret, tokens) are never included. */
    public Map<String, Object> export(Long id) {
        User u = user(id);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("exportedAt", java.time.Instant.now());
        out.put("account", Map.of("fullName", u.getFullName(), "email", u.getEmail(), "createdAt", u.getCreatedAt(), "mfaEnabled", u.isMfaEnabled()));
        out.put("preferences", preferences(id));
        List<JobApplication> list = apps.findAll((root, q, cb) -> cb.equal(root.get("userId"), id));
        out.put("applications", list);
        out.put("applicationEvents", list.stream().flatMap(a -> events.findByApplicationIdAndUserIdOrderByOccurredAtDesc(a.getId(), id).stream()).toList());
        out.put("interviews", interviews.findByUserIdOrderByStartsAtAsc(id));
        out.put("calendarEvents", calendar.findByUserIdAndStatusAndStartsAtBetweenOrderByStartsAtAsc(id, "ACTIVE", java.time.Instant.EPOCH, java.time.Instant.parse("2100-01-01T00:00:00Z")));
        List<EmailDetection> ds = detections.findByUserIdOrderByCreatedAtDesc(id);
        out.put("emailDetections", ds);
        out.put("importedEmails", emails.findAllById(ds.stream().map(EmailDetection::getImportedEmailId).toList()));
        out.put("gmailIntegration", integrations.findByUserId(id).map(g -> Map.of("status", g.getStatus(), "googleEmail", String.valueOf(g.getGoogleEmail()))).orElse(Map.of("status", "DISCONNECTED")));
        return out;
    }

    /** Hard delete. All user data is removed by ON DELETE CASCADE foreign keys; Gmail access is revoked first. */
    @Transactional
    public void deleteAccount(Long id, String password, String mfaCode, String confirmText) {
        if (!"DELETE".equals(confirmText)) throw ApiException.bad("Type DELETE to confirm");
        User u = user(id);
        mfa.reauth(u, password, mfaCode);
        gmail.disconnect(id);
        jdbc.update("DELETE FROM users WHERE id = ?", id);
    }

    private static String clip(String s, int n) { return s.length() > n ? s.substring(0, n) : s; }
    private static String blankToNull(String s) { return s == null || s.isBlank() ? null : s; }
}
