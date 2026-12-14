package com.jobtracker.unit;

import static org.junit.jupiter.api.Assertions.*;

import com.jobtracker.config.AppProperties;
import com.jobtracker.service.CryptoService;
import org.junit.jupiter.api.Test;

class CryptoServiceTest {
    private static final String KEY = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="; // test key only
    private CryptoService svc(String key) { return new CryptoService(new AppProperties(null, key, false, null, null, null)); }

    @Test void roundTripAndRandomIv() {
        CryptoService c = svc(KEY);
        String e = c.encrypt("1//refresh-token");
        assertEquals("1//refresh-token", c.decrypt(e));
        assertNotEquals(c.encrypt("x"), c.encrypt("x"));
        assertFalse(e.contains("refresh"));
    }
    @Test void tamperingIsDetected() {
        CryptoService c = svc(KEY);
        char[] ch = c.encrypt("secret").toCharArray();
        ch[ch.length - 3] = ch[ch.length - 3] == 'A' ? 'B' : 'A';
        assertThrows(IllegalStateException.class, () -> c.decrypt(new String(ch)));
    }
    @Test void wrongKeyCannotDecrypt() {
        String e = svc(KEY).encrypt("secret");
        assertThrows(IllegalStateException.class, () -> svc("QUJDREVGR0hJSktMTU5PUFFSU1RVVldYWVowMTIzNDU2Nzg5").decrypt(e));
    }
    @Test void missingOrShortKeyRefusesToStart() {
        assertThrows(IllegalStateException.class, () -> svc(""));
        assertThrows(IllegalStateException.class, () -> svc("c2hvcnQ="));
    }
}
