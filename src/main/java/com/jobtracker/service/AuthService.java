package com.jobtracker.service;

import com.jobtracker.common.ApiException;
import com.jobtracker.config.AppProperties;
import com.jobtracker.domain.*;
import com.jobtracker.repository.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    static final String MFA_USER = "MFA_PENDING_USER", MFA_TS = "MFA_PENDING_TS";
    private final UserRepository users; private final UserPreferencesRepository prefs;
    private final VerificationCodeRepository codes; private final PasswordResetTokenRepository resets;
    private final PasswordEncoder encoder; private final MailService mail; private final RateLimiter limiter;
    private final MfaService mfa; private final AppProperties props;
    private final SecureRandom random = new SecureRandom();
    private final String dummyHash;

    public AuthService(UserRepository users, UserPreferencesRepository prefs, VerificationCodeRepository codes,
                       PasswordResetTokenRepository resets, PasswordEncoder encoder, MailService mail,
                       RateLimiter limiter, MfaService mfa, AppProperties props) {
        this.users = users; this.prefs = prefs; this.codes = codes; this.resets = resets; this.encoder = encoder;
        this.mail = mail; this.limiter = limiter; this.mfa = mfa; this.props = props;
        this.dummyHash = encoder.encode("timing-equalisation-dummy");
    }

    public static void validatePassword(String pw) {
        if (pw == null || pw.length() < 10 || pw.length() > 100 || !pw.matches(".*[A-Za-z].*") || !pw.matches(".*\\d.*"))
            throw ApiException.bad("Password must be 10-100 characters and contain at least one letter and one digit");
    }

    @Transactional
    public Map<String, Object> register(String fullName, String email, String password, String ip) {
        limiter.check("register:" + ip, 10, Duration.ofHours(1));
        validatePassword(password);
        String em = email.trim().toLowerCase();
        User u = users.findByEmailIgnoreCase(em).orElse(null);
        if (u != null && u.getStatus() == UserStatus.ACTIVE) throw ApiException.conflict("An account with this email already exists");
        if (u == null) { u = new User(); u.setEmail(em); }
        u.setFullName(fullName.trim()); u.setPasswordHash(encoder.encode(password));
        if (props.devAutoVerifyEmail()) u.setStatus(UserStatus.ACTIVE);
        u = users.save(u);
        if (prefs.findByUserId(u.getId()).isEmpty()) { UserPreferences p = new UserPreferences(); p.setUserId(u.getId()); prefs.save(p); }
        if (props.devAutoVerifyEmail()) return Map.of("verified", true);
        issueCode(u, "SIGNUP", null);
        return Map.of("verified", false, "email", em);
    }

    @Transactional
    public void resend(String email, String ip) {
        limiter.check("resend:" + ip, 10, Duration.ofHours(1));
        users.findByEmailIgnoreCase(email.trim()).filter(u -> u.getStatus() == UserStatus.PENDING).ifPresent(u -> issueCode(u, "SIGNUP", null));
        // identical response whether or not the account exists
    }

    @Transactional
    public void verifySignup(String email, String code, HttpServletRequest req, HttpServletResponse res) {
        User u = users.findByEmailIgnoreCase(email.trim()).filter(x -> x.getStatus() == UserStatus.PENDING)
            .orElseThrow(() -> ApiException.bad("Invalid or expired code"));
        checkCode(u.getId(), "SIGNUP", code);
        u.setStatus(UserStatus.ACTIVE); users.save(u);
        establishSession(u, req, res);
    }

    /** Returns {mfaRequired:true} when a second factor is needed; otherwise establishes the session. */
    @Transactional
    public Map<String, Object> login(String email, String password, HttpServletRequest req, HttpServletResponse res) {
        String key = "login:" + req.getRemoteAddr() + ":" + email.trim().toLowerCase();
        limiter.check(key, 6, Duration.ofMinutes(15));
        User u = users.findByEmailIgnoreCase(email.trim()).orElse(null);
        // always run one BCrypt comparison to blunt timing-based account enumeration
        boolean ok = u != null && encoder.matches(password, u.getPasswordHash());
        if (u == null) encoder.matches(password, dummyHash);
        if (!ok) throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        if (u.getStatus() != UserStatus.ACTIVE) throw new ApiException(HttpStatus.FORBIDDEN, "Please verify your email first", Map.of("needsVerification", true));
        if (u.isMfaEnabled()) {
            HttpSession s = req.getSession(true);
            s.setAttribute(MFA_USER, u.getId()); s.setAttribute(MFA_TS, System.currentTimeMillis());
            return Map.of("mfaRequired", true);
        }
        limiter.reset(key);
        establishSession(u, req, res);
        return Map.of("mfaRequired", false);
    }

    @Transactional
    public void verifyMfa(String code, HttpServletRequest req, HttpServletResponse res) {
        HttpSession s = req.getSession(false);
        Object id = s == null ? null : s.getAttribute(MFA_USER);
        Object ts = s == null ? null : s.getAttribute(MFA_TS);
        if (!(id instanceof Long uid) || !(ts instanceof Long t) || System.currentTimeMillis() - t > 5 * 60_000L)
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Login expired. Please sign in again.");
        limiter.check("mfa-login:" + uid, 6, Duration.ofMinutes(10));
        User u = users.findById(uid).orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Login expired"));
        if (!mfa.verifySecondFactor(u, code)) throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid authenticator or recovery code");
        establishSession(u, req, res);
    }

    @Transactional
    public void forgotPassword(String email, String ip) {
        limiter.check("forgot:" + ip, 8, Duration.ofHours(1));
        users.findByEmailIgnoreCase(email.trim()).filter(u -> u.getStatus() == UserStatus.ACTIVE).ifPresent(u -> {
            byte[] raw = new byte[32]; random.nextBytes(raw);
            String token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
            PasswordResetToken t = new PasswordResetToken();
            t.setUserId(u.getId()); t.setTokenHash(sha256(token)); t.setExpiresAt(Instant.now().plus(Duration.ofMinutes(30)));
            resets.save(t);
            mail.send(u.getEmail(), "Reset your JobTracker password",
                "Use this link within 30 minutes to reset your password:\n" + props.baseUrl() + "/reset.html?token=" + token
                + "\n\nIf you did not request this, you can ignore this email.");
        });
    }

    @Transactional
    public void resetPassword(String token, String newPassword) {
        validatePassword(newPassword);
        PasswordResetToken t = resets.findByTokenHash(sha256(token)).orElseThrow(() -> ApiException.bad("Invalid or expired reset link"));
        if (t.isUsed() || t.getExpiresAt().isBefore(Instant.now())) throw ApiException.bad("Invalid or expired reset link");
        t.setUsed(true); resets.save(t);
        User u = users.findById(t.getUserId()).orElseThrow(() -> ApiException.bad("Invalid or expired reset link"));
        u.setPasswordHash(encoder.encode(newPassword)); users.save(u);
    }

    // ---------- verification-code helpers (also used for e-mail change) ----------
    @Transactional
    public void issueCode(User u, String purpose, String newEmail) {
        codes.findFirstByUserIdAndPurposeAndUsedFalseOrderByIdDesc(u.getId(), purpose).ifPresent(prev -> {
            if (prev.getLastSentAt().isAfter(Instant.now().minusSeconds(60)))
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Please wait a minute before requesting another code");
            prev.setUsed(true); codes.save(prev);
        });
        String otp = String.format("%06d", random.nextInt(1_000_000));
        VerificationCode c = new VerificationCode();
        c.setUserId(u.getId()); c.setPurpose(purpose); c.setNewEmail(newEmail); c.setCodeHash(encoder.encode(otp));
        c.setExpiresAt(Instant.now().plus(Duration.ofMinutes(5)));
        codes.save(c);
        mail.send(newEmail != null ? newEmail : u.getEmail(), "Your JobTracker verification code",
            "Your verification code is " + otp + ". It expires in 5 minutes. Never share this code.");
    }

    @Transactional
    public VerificationCode checkCode(Long userId, String purpose, String code) {
        VerificationCode c = codes.findFirstByUserIdAndPurposeAndUsedFalseOrderByIdDesc(userId, purpose)
            .orElseThrow(() -> ApiException.bad("Invalid or expired code"));
        if (c.getExpiresAt().isBefore(Instant.now()) || c.getAttempts() >= 5) { c.setUsed(true); codes.save(c); throw ApiException.bad("Invalid or expired code"); }
        if (code == null || !encoder.matches(code.trim(), c.getCodeHash())) { c.setAttempts(c.getAttempts() + 1); codes.save(c); throw ApiException.bad("Invalid or expired code"); }
        c.setUsed(true); codes.save(c);          // single use
        return c;
    }

    public void establishSession(User u, HttpServletRequest req, HttpServletResponse res) {
        HttpSession old = req.getSession(false);
        if (old != null) { old.removeAttribute(MFA_USER); old.removeAttribute(MFA_TS); req.changeSessionId(); } else req.getSession(true);
        SecurityContext ctx = SecurityContextHolder.createEmptyContext();
        ctx.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(u.getId(), null, List.of(new SimpleGrantedAuthority("ROLE_USER"))));
        SecurityContextHolder.setContext(ctx);
        new HttpSessionSecurityContextRepository().saveContext(ctx, req, res);
        u.setLastLoginAt(Instant.now()); users.save(u);
    }

    static String sha256(String s) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8))); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }
}
