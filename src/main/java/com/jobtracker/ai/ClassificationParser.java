package com.jobtracker.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobtracker.domain.EmailEventType;
import com.jobtracker.domain.InterviewOutcome;
import java.time.*;
import java.time.format.DateTimeFormatter;

/** Every model answer is untrusted: strictly validated, truncated and normalised here before it touches the database. */
public final class ClassificationParser {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private ClassificationParser() {}

    public static Classification parse(String raw, String classifierName) throws Exception {
        int a = raw.indexOf('{'), b = raw.lastIndexOf('}');
        if (a < 0 || b <= a) throw new IllegalArgumentException("No JSON object in model output");
        JsonNode n = MAPPER.readTree(raw.substring(a, b + 1));
        boolean related = n.path("isJobRelated").asBoolean(false);
        EmailEventType type;
        try { type = EmailEventType.valueOf(text(n, "eventType", 40).toUpperCase()); } catch (Exception e) { type = related ? EmailEventType.OTHER_JOB_RELATED : EmailEventType.NOT_JOB_RELATED; }
        if (type == EmailEventType.NOT_JOB_RELATED) related = false;
        if (!related) type = EmailEventType.NOT_JOB_RELATED;

        LocalDate idate = date(text(n, "interviewDate", 10));
        LocalTime itime = time(text(n, "interviewTime", 5));
        String tz = zone(text(n, "timezone", 64));
        String dt = text(n, "interviewDateTime", 40);                  // also accept the single-field ISO form
        if (dt != null && idate == null) {
            try { OffsetDateTime o = OffsetDateTime.parse(dt); idate = o.toLocalDate(); itime = o.toLocalTime().withSecond(0).withNano(0); if (tz == null) tz = o.getOffset().getId().replace("Z", "UTC"); }
            catch (Exception ignored) { /* leave null: never invent */ }
        }
        String mode = text(n, "mode", 20);
        mode = mode == null ? null : (mode.toUpperCase().matches("ONLINE|ONSITE|PHONE") ? mode.toUpperCase() : null);
        InterviewOutcome outcome = null;
        try { String o = text(n, "interviewOutcome", 20); if (o != null) outcome = InterviewOutcome.valueOf(o.toUpperCase()); } catch (Exception ignored) {}
        double conf = Math.max(0, Math.min(1, n.path("confidence").asDouble(0)));
        String company = text(n, "company", 200), role = text(n, "role", 200);
        if (related && (company == null || role == null)) conf = Math.min(conf, 0.6);
        return new Classification(related, type, company, role, date(text(n, "applicationDate", 10)), idate, itime, tz,
            text(n, "round", 100), mode, url(text(n, "meetingLink", 1000)), text(n, "location", 255), text(n, "offerInfo", 2000),
            date(text(n, "responseDeadline", 10)), outcome, conf, classifierName);
    }

    static String text(JsonNode n, String f, int max) {
        JsonNode v = n.get(f);
        if (v == null || v.isNull() || !v.isValueNode()) return null;
        String s = v.asText().replaceAll("\\p{Cntrl}", " ").trim();
        if (s.isEmpty() || s.equalsIgnoreCase("null")) return null;
        return s.length() > max ? s.substring(0, max) : s;
    }
    static LocalDate date(String s) { try { return s == null ? null : LocalDate.parse(s); } catch (Exception e) { return null; } }
    static LocalTime time(String s) { try { return s == null ? null : LocalTime.parse(s, DateTimeFormatter.ofPattern("H:mm")); } catch (Exception e) { return null; } }
    static String zone(String s) { try { if (s == null) return null; ZoneId.of(s); return s; } catch (Exception e) { return null; } }
    static String url(String s) { return s != null && s.matches("(?i)^https?://[^\\s<>\"']+$") ? s : null; }
}
