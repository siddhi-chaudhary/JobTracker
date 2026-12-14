import com.jobtracker.ai.*;
import com.jobtracker.config.AppProperties;
import com.jobtracker.service.*;
import java.time.Instant;
public class Verify {
  static int fails = 0;
  static void check(String name, boolean ok) { System.out.println((ok ? "PASS  " : "FAIL  ") + name); if (!ok) fails++; }
  public static void main(String[] a) throws Exception {
    TotpService t = new TotpService();
    String secret = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";            // RFC 6238 test secret "12345678901234567890"
    check("RFC6238 vector t=59 -> 287082", t.codeFor(secret, 59 / 30).equals("287082"));
    check("RFC6238 vector t=1111111109 -> 081804", t.codeFor(secret, 1111111109L / 30).equals("081804"));
    check("verify accepts current code", t.verifyAt(secret, "287082", 59_000L));
    check("verify accepts +-1 step skew", t.verifyAt(secret, "287082", 59_000L + 30_000L));
    check("verify rejects code 3 steps away", !t.verifyAt(secret, "287082", 59_000L + 120_000L));
    check("verify rejects non-numeric", !t.verifyAt(secret, "abc123", 59_000L));
    String s = t.newSecret(); check("new secret is 32 base32 chars", s.matches("[A-Z2-7]{32}"));
    check("otpauth uri", t.otpauthUri(s, "a@b.com").startsWith("otpauth://totp/JobTracker:a%40b.com?secret=" + s));

    CryptoService c = new CryptoService(new AppProperties(null, "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=", false, null, null, null));
    String enc = c.encrypt("1//refresh-token-value");
    check("AES-GCM round trip", c.decrypt(enc).equals("1//refresh-token-value"));
    check("ciphertext differs per call (random IV)", !c.encrypt("x").equals(c.encrypt("x")));
    check("ciphertext hides plaintext", !enc.contains("refresh"));
    char[] ch = enc.toCharArray(); ch[ch.length - 3] = ch[ch.length - 3] == 'A' ? 'B' : 'A';
    boolean tamperRejected = false; try { c.decrypt(new String(ch)); } catch (IllegalStateException e) { tamperRejected = true; }
    check("tampered ciphertext rejected (GCM auth tag)", tamperRejected);
    boolean badKey = false; try { new CryptoService(new AppProperties(null, "c2hvcnQ=", false, null, null, null)); } catch (IllegalStateException e) { badKey = true; }
    check("short key refused", badKey);

    HeuristicClassifier h = new HeuristicClassifier();
    Classification r = h.classify("Interview invitation", "ABC Technologies Careers <jobs@abc.com>",
      "Congratulations! Your interview for the Java Developer position at ABC Technologies has been scheduled for 15 December 2026 at 11:00 AM. Join: https://meet.google.com/abc-defg-hij", Instant.now());
    check("heuristic: interview invitation type", r.eventType().name().equals("INTERVIEW_INVITATION"));
    check("heuristic: company from sender", "ABC Technologies".equals(r.company()));
    check("heuristic: role extracted", "Java Developer".equals(r.role()));
    check("heuristic: date 2026-12-15", r.interviewDate() != null && r.interviewDate().toString().equals("2026-12-15"));
    check("heuristic: time 11:00", r.interviewTime() != null && r.interviewTime().toString().equals("11:00"));
    check("heuristic: meeting link", "https://meet.google.com/abc-defg-hij".equals(r.meetingLink()));
    check("heuristic: low confidence (<0.85)", r.confidence() < 0.85);
    check("heuristic: rejection", h.classify("Update", "x@y.com", "Unfortunately we will not be moving forward", Instant.now()).eventType().name().equals("REJECTION"));
    check("heuristic: newsletter is not job related", !h.classify("Weekly digest", "news@z.com", "Top 10 gadgets this week", Instant.now()).jobRelated());
    System.out.println(fails == 0 ? "\nALL CHECKS PASSED" : "\n" + fails + " CHECK(S) FAILED");
    System.exit(fails);
  }
}
