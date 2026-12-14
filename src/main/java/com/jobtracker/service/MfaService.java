package com.jobtracker.service;

import com.jobtracker.common.ApiException;
import com.jobtracker.domain.RecoveryCode;
import com.jobtracker.domain.User;
import com.jobtracker.repository.RecoveryCodeRepository;
import com.jobtracker.repository.UserRepository;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MfaService {
    private static final String CODE_CHARS = "abcdefghjkmnpqrstuvwxyz23456789";
    private final TotpService totp; private final CryptoService crypto; private final UserRepository users;
    private final RecoveryCodeRepository recovery; private final PasswordEncoder encoder; private final RateLimiter limiter;
    private final SecureRandom random = new SecureRandom();

    public MfaService(TotpService totp, CryptoService crypto, UserRepository users, RecoveryCodeRepository recovery,
                      PasswordEncoder encoder, RateLimiter limiter) {
        this.totp = totp; this.crypto = crypto; this.users = users; this.recovery = recovery; this.encoder = encoder; this.limiter = limiter;
    }

    /** Step 1 of enrolment: create a secret (stored encrypted, MFA still OFF) and return QR + manual key. */
    @Transactional
    public Map<String, Object> setup(User u) {
        if (u.isMfaEnabled()) throw ApiException.conflict("Two-factor authentication is already enabled");
        String secret = totp.newSecret();
        u.setMfaSecretEnc(crypto.encrypt(secret));
        users.save(u);
        String uri = totp.otpauthUri(secret, u.getEmail());
        return Map.of("secret", secret, "otpauthUri", uri, "qrCode", totp.qrDataUri(uri));
    }

    /** Step 2: MFA turns on only after the user proves possession of the authenticator. Returns recovery codes ONCE. */
    @Transactional
    public List<String> enable(User u, String code) {
        if (u.isMfaEnabled()) throw ApiException.conflict("Two-factor authentication is already enabled");
        if (u.getMfaSecretEnc() == null) throw ApiException.bad("Start setup first");
        limiter.check("mfa-enable:" + u.getId(), 8, java.time.Duration.ofMinutes(10));
        if (!totp.verify(crypto.decrypt(u.getMfaSecretEnc()), code)) throw ApiException.bad("Invalid authenticator code");
        u.setMfaEnabled(true); users.save(u);
        return regenerateCodes(u.getId());
    }

    @Transactional
    public void disable(User u, String password, String code) {
        reauth(u, password, code);
        u.setMfaEnabled(false); u.setMfaSecretEnc(null); users.save(u);
        recovery.deleteByUserId(u.getId());
    }

    @Transactional
    public List<String> regenerate(User u, String password, String code) {
        if (!u.isMfaEnabled()) throw ApiException.bad("Two-factor authentication is not enabled");
        reauth(u, password, code);
        return regenerateCodes(u.getId());
    }

    public void reauth(User u, String password, String code) {
        limiter.check("reauth:" + u.getId(), 8, java.time.Duration.ofMinutes(10));
        if (password == null || !encoder.matches(password, u.getPasswordHash())) throw ApiException.bad("Password is incorrect");
        if (u.isMfaEnabled() && !verifySecondFactor(u, code)) throw ApiException.bad("Invalid authenticator or recovery code");
    }

    /** Accepts a TOTP code or a single-use recovery code. */
    @Transactional
    public boolean verifySecondFactor(User u, String code) {
        if (code == null || code.isBlank() || u.getMfaSecretEnc() == null) return false;
        String c = code.trim();
        if (c.matches("\\d{6}")) return totp.verify(crypto.decrypt(u.getMfaSecretEnc()), c);
        String norm = c.toLowerCase();
        for (RecoveryCode rc : recovery.findByUserIdAndUsedFalse(u.getId())) {
            if (encoder.matches(norm, rc.getCodeHash())) { rc.setUsed(true); recovery.save(rc); return true; }
        }
        return false;
    }

    public long remainingCodes(Long userId) { return recovery.countByUserIdAndUsedFalse(userId); }

    private List<String> regenerateCodes(Long userId) {
        recovery.deleteByUserId(userId);
        List<String> plain = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            String code = rnd(5) + "-" + rnd(5);
            plain.add(code);
            RecoveryCode rc = new RecoveryCode(); rc.setUserId(userId); rc.setCodeHash(encoder.encode(code)); recovery.save(rc);
        }
        return plain;
    }
    private String rnd(int n) { StringBuilder sb = new StringBuilder(); for (int i = 0; i < n; i++) sb.append(CODE_CHARS.charAt(random.nextInt(CODE_CHARS.length()))); return sb.toString(); }
}
