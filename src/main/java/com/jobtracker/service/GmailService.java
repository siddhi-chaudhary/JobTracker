package com.jobtracker.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.jobtracker.ai.AiClassificationService;
import com.jobtracker.ai.Classification;
import com.jobtracker.common.ApiException;
import com.jobtracker.config.AppProperties;
import com.jobtracker.domain.*;
import com.jobtracker.repository.*;
import jakarta.servlet.http.HttpSession;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/** Read-only Gmail access (scope gmail.readonly). Tokens never leave the server; refresh tokens are AES-256-GCM encrypted at rest. */
@Service
public class GmailService {
    public static final String SCOPE = "https://www.googleapis.com/auth/gmail.readonly";
    private static final Logger log = LoggerFactory.getLogger(GmailService.class);
    private static final String KEYWORDS = "(application OR applied OR interview OR assessment OR offer OR candidate OR recruiter OR hiring OR position OR \"next steps\" OR \"your resume\") -category:promotions -category:social";
    private static final String STATE_ATTR = "GOOGLE_OAUTH_STATE";

    private final AppProperties props; private final GmailIntegrationRepository integrations; private final ImportedEmailRepository emails;
    private final EmailDetectionRepository detections; private final GmailSyncRunRepository runs; private final CryptoService crypto;
    private final AiClassificationService ai; private final RestClient http; private final SecureRandom random = new SecureRandom();

    static class RevokedException extends RuntimeException {}

    public GmailService(AppProperties props, GmailIntegrationRepository integrations, ImportedEmailRepository emails, EmailDetectionRepository detections,
                        GmailSyncRunRepository runs, CryptoService crypto, AiClassificationService ai, RestClient.Builder builder) {
        this.props = props; this.integrations = integrations; this.emails = emails; this.detections = detections; this.runs = runs;
        this.crypto = crypto; this.ai = ai; this.http = builder.build();
    }

    // ------------------------------------------------------------------ connect
    public String authUrl(HttpSession session) {
        if (!props.google().configured()) throw ApiException.bad("Google OAuth is not configured on this server (GOOGLE_CLIENT_ID / GOOGLE_CLIENT_SECRET)");
        byte[] b = new byte[24]; random.nextBytes(b);
        String state = Base64.getUrlEncoder().withoutPadding().encodeToString(b);
        session.setAttribute(STATE_ATTR, state);
        return "https://accounts.google.com/o/oauth2/v2/auth?client_id=" + enc(props.google().clientId())
            + "&redirect_uri=" + enc(props.google().redirectUri()) + "&response_type=code&scope=" + enc(SCOPE)
            + "&access_type=offline&prompt=consent&include_granted_scopes=false&state=" + enc(state);
    }

    public void handleCallback(Long userId, String code, String state, HttpSession session) {
        Object expected = session.getAttribute(STATE_ATTR);
        session.removeAttribute(STATE_ATTR);
        if (expected == null || state == null || !MessageDigestEq.eq(expected.toString(), state)) throw ApiException.bad("Invalid OAuth state");
        JsonNode tok = tokenRequest(form("grant_type", "authorization_code", "code", code, "redirect_uri", props.google().redirectUri()));
        String refresh = tok.path("refresh_token").asText(null), access = tok.path("access_token").asText(null);
        if (refresh == null || access == null) throw ApiException.bad("Google did not return offline access. Remove JobTracker from your Google account permissions and try again.");
        if (!tok.path("scope").asText("").contains("gmail.readonly")) throw ApiException.bad("The required read-only Gmail permission was not granted");
        JsonNode profile = http.get().uri("https://gmail.googleapis.com/gmail/v1/users/me/profile").header("Authorization", "Bearer " + access).retrieve().body(JsonNode.class);
        GmailIntegration g = integrations.findByUserId(userId).orElseGet(GmailIntegration::new);
        g.setUserId(userId); g.setGoogleEmail(profile.path("emailAddress").asText(null)); g.setRefreshTokenEnc(crypto.encrypt(refresh));
        g.setStatus(GmailStatus.CONNECTED); g.setScope(SCOPE); g.setConnectedAt(Instant.now()); g.setLastSyncStatus(null); g.setLastSyncMessage(null);
        integrations.save(g);
        CompletableFuture.runAsync(() -> syncQuietly(userId));          // initial synchronisation
    }

    // ------------------------------------------------------------------ status / disconnect / delete data
    public Map<String, Object> status(Long userId) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("configured", props.google().configured());
        m.put("aiProvider", ai.providerName());
        GmailIntegration g = integrations.findByUserId(userId).orElse(null);
        m.put("status", g == null ? GmailStatus.DISCONNECTED : g.getStatus());
        m.put("connected", g != null && g.getStatus() == GmailStatus.CONNECTED);
        m.put("googleEmail", g != null && g.getStatus() == GmailStatus.CONNECTED ? g.getGoogleEmail() : null);
        m.put("lastSyncAt", g == null ? null : g.getLastSyncAt());
        m.put("lastSyncStatus", g == null ? null : g.getLastSyncStatus());
        m.put("lastSyncMessage", g == null ? null : g.getLastSyncMessage());
        m.put("needsReconnect", g != null && (g.getStatus() == GmailStatus.REVOKED || g.getStatus() == GmailStatus.ERROR));
        m.put("history", runs.findTop10ByUserIdOrderByIdDesc(userId));
        return m;
    }

    /** Stops sync first (local state), then revokes at Google. Manual data is never touched. */
    public Map<String, Object> disconnect(Long userId) {
        GmailIntegration g = integrations.findByUserId(userId).orElse(null);
        if (g == null || g.getStatus() == GmailStatus.DISCONNECTED) return Map.of("disconnected", true, "revoked", false);
        String token = null;
        try { if (g.getRefreshTokenEnc() != null) token = crypto.decrypt(g.getRefreshTokenEnc()); } catch (Exception ignored) {}
        g.setRefreshTokenEnc(null); g.setStatus(GmailStatus.DISCONNECTED); g.setGoogleEmail(null); integrations.save(g);   // credentials gone, scheduler skips immediately
        boolean revoked = false;
        if (token != null) {
            try { http.post().uri("https://oauth2.googleapis.com/revoke").contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form("token", token)).retrieve().toBodilessEntity(); revoked = true; }
            catch (Exception e) { log.warn("Google token revocation call failed: {}", e.getClass().getSimpleName()); }
        }
        return Map.of("disconnected", true, "revoked", revoked);
    }

    public void deleteImportedData(Long userId) { emails.deleteByUserId(userId); }   // detections cascade; applications/interviews untouched

    // ------------------------------------------------------------------ synchronisation
    @Scheduled(fixedDelayString = "${app.google.sync-interval-ms:900000}", initialDelayString = "60000")
    public void syncAll() {
        if (!props.google().configured()) return;
        for (GmailIntegration g : integrations.findByStatus(GmailStatus.CONNECTED)) syncQuietly(g.getUserId());
    }
    private void syncQuietly(Long userId) { try { sync(userId); } catch (Exception e) { log.warn("Gmail sync failed for a user: {}", e.getClass().getSimpleName()); } }

    public GmailSyncRun sync(Long userId) {
        GmailIntegration g = integrations.findByUserId(userId).filter(x -> x.getStatus() == GmailStatus.CONNECTED && x.getRefreshTokenEnc() != null)
            .orElseThrow(() -> ApiException.bad("Gmail is not connected"));
        GmailSyncRun run = new GmailSyncRun(); run.setUserId(userId); run.setStatus("RUNNING"); run = runs.save(run);
        Instant started = Instant.now();
        int fetched = 0, created = 0;
        try {
            String access = accessToken(g);
            String q = (g.getLastSyncAt() == null ? "newer_than:90d " : "after:" + (g.getLastSyncAt().getEpochSecond() - 86400) + " ") + KEYWORDS;
            String page = null; int pages = 0;
            do {
                JsonNode list = gmail(access, "https://gmail.googleapis.com/gmail/v1/users/me/messages?q={q}&maxResults=50" + (page == null ? "" : "&pageToken=" + enc(page)), q);
                for (JsonNode m : list.path("messages")) {
                    if (!stillConnected(userId)) { run.setMessage("Stopped: Gmail was disconnected"); finish(run, "STOPPED", fetched, created); return run; }
                    String id = m.path("id").asText();
                    if (emails.existsByUserIdAndGmailMessageId(userId, id)) continue;
                    fetched++;
                    if (importOne(userId, access, id)) created++;
                }
                page = list.path("nextPageToken").asText(null);
            } while (page != null && ++pages < 3);
            g = integrations.findByUserId(userId).orElse(g);
            if (g.getStatus() == GmailStatus.CONNECTED) { g.setLastSyncAt(started); g.setLastSyncStatus("OK"); g.setLastSyncMessage(fetched + " new messages checked, " + created + " need review"); integrations.save(g); }
            finish(run, "OK", fetched, created);
        } catch (RevokedException e) {
            g = integrations.findByUserId(userId).orElse(g);
            g.setStatus(GmailStatus.REVOKED); g.setRefreshTokenEnc(null); g.setLastSyncStatus("REVOKED");
            g.setLastSyncMessage("Google access was revoked or expired. Please reconnect Gmail."); integrations.save(g);
            run.setMessage("Authorization revoked"); finish(run, "REVOKED", fetched, created);
        } catch (Exception e) {
            g = integrations.findByUserId(userId).orElse(g);
            g.setLastSyncStatus("ERROR"); g.setLastSyncMessage("Sync failed. It will be retried automatically."); integrations.save(g);
            run.setMessage(e.getClass().getSimpleName()); finish(run, "ERROR", fetched, created);
        }
        return run;
    }

    private boolean importOne(Long userId, String access, String id) {
        JsonNode msg = gmail(access, "https://gmail.googleapis.com/gmail/v1/users/me/messages/{id}?format=full", id);
        Map<String, String> h = new HashMap<>();
        for (JsonNode x : msg.path("payload").path("headers")) h.put(x.path("name").asText().toLowerCase(), x.path("value").asText());
        String subject = clip(h.get("subject"), 500), from = clip(h.get("from"), 320);
        Instant received = msg.hasNonNull("internalDate") ? Instant.ofEpochMilli(msg.path("internalDate").asLong()) : null;
        String body = bodyText(msg.path("payload"));
        if (body.isBlank()) body = msg.path("snippet").asText("");
        Classification c = ai.classify(subject, from, body, received);

        ImportedEmail e = new ImportedEmail(); e.setUserId(userId); e.setGmailMessageId(id); e.setThreadId(msg.path("threadId").asText(null));
        e.setReceivedAt(received);
        if (c.jobRelated()) { e.setSubject(subject); e.setSender(from); e.setExcerpt(clip(body.replaceAll("\\d{9,}", "[number]"), 2000)); }   // non-job mail: only the id is kept (dedupe)
        try { e = emails.save(e); } catch (DataIntegrityViolationException dup) { return false; }
        if (!c.jobRelated()) return false;
        EmailDetection d = new EmailDetection();
        d.setUserId(userId); d.setImportedEmailId(e.getId()); d.setJobRelated(true); d.setEventType(c.eventType());
        d.setCompany(c.company()); d.setRole(c.role()); d.setApplicationDate(c.applicationDate()); d.setInterviewDate(c.interviewDate()); d.setInterviewTime(c.interviewTime());
        d.setTimezone(c.timezone()); d.setRoundName(c.roundName()); d.setMode(c.mode()); d.setMeetingLink(c.meetingLink()); d.setLocation(c.location());
        d.setOfferInfo(c.offerInfo()); d.setResponseDeadline(c.responseDeadline()); d.setInterviewOutcome(c.interviewOutcome());
        d.setConfidence(c.confidence()); d.setClassifier(c.classifier());
        detections.save(d);
        return true;
    }

    private void finish(GmailSyncRun run, String status, int fetched, int created) {
        run.setStatus(status); run.setFetched(fetched); run.setNewDetections(created); run.setFinishedAt(Instant.now()); runs.save(run);
    }
    private boolean stillConnected(Long userId) { return integrations.findByUserId(userId).map(x -> x.getStatus() == GmailStatus.CONNECTED).orElse(false); }

    // ------------------------------------------------------------------ http helpers
    private String accessToken(GmailIntegration g) {
        String refresh = crypto.decrypt(g.getRefreshTokenEnc());
        try { return tokenRequest(form("grant_type", "refresh_token", "refresh_token", refresh)).path("access_token").asText(); }
        catch (RestClientResponseException e) {
            if (e.getStatusCode().value() == 400 || e.getStatusCode().value() == 401) throw new RevokedException();
            throw e;
        }
    }
    private JsonNode tokenRequest(MultiValueMap<String, String> f) {
        f.add("client_id", props.google().clientId()); f.add("client_secret", props.google().clientSecret());
        try { return http.post().uri("https://oauth2.googleapis.com/token").contentType(MediaType.APPLICATION_FORM_URLENCODED).body(f).retrieve().body(JsonNode.class); }
        catch (RestClientResponseException e) { if (e.getStatusCode().value() >= 500) throw e; throw e; }
    }
    private JsonNode gmail(String access, String template, Object... vars) {
        try { return http.get().uri(template, vars).header("Authorization", "Bearer " + access).retrieve().body(JsonNode.class); }
        catch (RestClientResponseException e) { if (e.getStatusCode().value() == 401) throw new RevokedException(); throw e; }
    }
    private static MultiValueMap<String, String> form(String... kv) { MultiValueMap<String, String> f = new LinkedMultiValueMap<>(); for (int i = 0; i + 1 < kv.length; i += 2) f.add(kv[i], kv[i + 1]); return f; }

    static String bodyText(JsonNode payload) {
        String plain = find(payload, "text/plain");
        if (plain != null) return plain;
        String html = find(payload, "text/html");
        return html == null ? "" : html.replaceAll("(?is)<(script|style).*?</\\1>", " ").replaceAll("<[^>]+>", " ").replaceAll("&nbsp;", " ").replaceAll("\\s+", " ").trim();
    }
    private static String find(JsonNode part, String mime) {
        if (mime.equals(part.path("mimeType").asText()) && part.path("body").hasNonNull("data"))
            return new String(Base64.getUrlDecoder().decode(part.path("body").path("data").asText()), StandardCharsets.UTF_8);
        for (JsonNode p : part.path("parts")) { String r = find(p, mime); if (r != null) return r; }
        return null;
    }
    private static String clip(String s, int n) { return s == null ? null : (s.length() > n ? s.substring(0, n) : s); }
    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

    private static final class MessageDigestEq {
        static boolean eq(String a, String b) { return java.security.MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8)); }
    }
}
