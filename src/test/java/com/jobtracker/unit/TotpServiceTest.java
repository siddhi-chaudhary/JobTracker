package com.jobtracker.unit;

import static org.junit.jupiter.api.Assertions.*;

import com.jobtracker.service.TotpService;
import org.junit.jupiter.api.Test;

class TotpServiceTest {
    private final TotpService totp = new TotpService();
    private static final String RFC_SECRET = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"; // ASCII "12345678901234567890"

    @Test void matchesRfc6238Vectors() {
        assertEquals("287082", totp.codeFor(RFC_SECRET, 59 / 30));
        assertEquals("081804", totp.codeFor(RFC_SECRET, 1111111109L / 30));
    }
    @Test void acceptsOneStepSkewOnly() {
        assertTrue(totp.verifyAt(RFC_SECRET, "287082", 59_000L));
        assertTrue(totp.verifyAt(RFC_SECRET, "287082", 89_000L));
        assertFalse(totp.verifyAt(RFC_SECRET, "287082", 179_000L));
    }
    @Test void rejectsMalformedCodes() {
        assertFalse(totp.verify(RFC_SECRET, null));
        assertFalse(totp.verify(RFC_SECRET, "12345"));
        assertFalse(totp.verify(RFC_SECRET, "abcdef"));
    }
    @Test void generatesProvisioningUri() {
        String s = totp.newSecret();
        assertTrue(s.matches("[A-Z2-7]{32}"));
        assertTrue(totp.otpauthUri(s, "me@example.com").startsWith("otpauth://totp/JobTracker:me%40example.com?secret=" + s));
        assertTrue(totp.qrDataUri(totp.otpauthUri(s, "me@example.com")).startsWith("data:image/png;base64,"));
    }
}
