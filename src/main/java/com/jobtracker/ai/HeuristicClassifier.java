package com.jobtracker.ai;

import com.jobtracker.domain.EmailEventType;
import java.time.*;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Keyword/regex classifier used ONLY when no AI provider is configured or the provider call fails.
 * It is not AI: it is deliberately low-confidence and every result still requires human review.
 */
public class HeuristicClassifier implements EmailClassifier {
    private static final Pattern URL = Pattern.compile("https?://[^\\s<>\")]+");
    private static final Pattern ISO = Pattern.compile("(\\d{4})-(\\d{2})-(\\d{2})");
    private static final Pattern DMY = Pattern.compile("(\\d{1,2})(?:st|nd|rd|th)?\\s+(january|february|march|april|may|june|july|august|september|october|november|december)\\s+(\\d{4})", Pattern.CASE_INSENSITIVE);
    private static final Pattern MDY = Pattern.compile("(january|february|march|april|may|june|july|august|september|october|november|december)\\s+(\\d{1,2})(?:st|nd|rd|th)?,?\\s+(\\d{4})", Pattern.CASE_INSENSITIVE);
    private static final Pattern TIME = Pattern.compile("\\b(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern ROLE = Pattern.compile("(?:for|as)\\s+(?:the\\s+|an?\\s+)?([A-Z][A-Za-z0-9+#./& -]{2,60}?)\\s+(?:position|role|opening|internship|job)\\b");
    private static final String[] MONTHS = {"january","february","march","april","may","june","july","august","september","october","november","december"};

    @Override public String name() { return "heuristic"; }

    @Override
    public Classification classify(String subject, String sender, String body, Instant receivedAt) {
        String text = ((subject == null ? "" : subject) + "\n" + (body == null ? "" : body));
        String t = text.toLowerCase(Locale.ROOT);
        EmailEventType type;
        if (has(t, "regret to inform", "unfortunately", "not moving forward", "will not be proceeding", "other candidates", "not selected")) type = EmailEventType.REJECTION;
        else if (has(t, "pleased to offer", "offer letter", "excited to offer", "job offer", "we would like to offer you")) type = EmailEventType.OFFER;
        else if (t.contains("interview") && has(t, "reschedul")) type = EmailEventType.INTERVIEW_RESCHEDULE;
        else if (t.contains("interview") && has(t, "cancel")) type = EmailEventType.INTERVIEW_CANCELLATION;
        else if (t.contains("interview") && has(t, "schedul", "invite", "invitation", "would like to", "slot", "availability")) type = EmailEventType.INTERVIEW_INVITATION;
        else if (has(t, "online assessment", "coding test", "coding challenge", "hackerrank", "codility", "online test", "assessment")) type = EmailEventType.ASSESSMENT_INVITATION;
        else if (has(t, "thank you for applying", "application received", "received your application", "thanks for applying", "application has been received")) type = EmailEventType.APPLICATION_CONFIRMATION;
        else if (has(t, "additional information", "please provide", "please send us", "documents required")) type = EmailEventType.ADDITIONAL_INFO_REQUEST;
        else return new Classification(false, EmailEventType.NOT_JOB_RELATED, null, null, null, null, null, null, null, null, null, null, null, null, null, 0.2, name());

        LocalDate d = type == EmailEventType.INTERVIEW_INVITATION || type == EmailEventType.INTERVIEW_RESCHEDULE ? findDate(text) : null;
        LocalTime tm = d == null ? null : findTime(text);
        String link = null; Matcher m = URL.matcher(text);
        while (m.find()) if (m.group().matches("(?i).*(zoom\\.us|meet\\.google|teams\\.microsoft|webex).*")) { link = m.group(); break; }
        String role = null; Matcher rm = ROLE.matcher(text); if (rm.find()) role = rm.group(1).trim();
        String mode = link != null ? "ONLINE" : null;
        return new Classification(true, type, company(sender), role, null, d, tm, null, null, mode, link, null, null, null, null, 0.45, name());
    }

    private static boolean has(String t, String... keys) { for (String k : keys) if (t.contains(k)) return true; return false; }

    static String company(String sender) {
        if (sender == null) return null;
        String display = sender.contains("<") ? sender.substring(0, sender.indexOf('<')).replace("\"", "").trim() : "";
        display = display.replaceAll("(?i)\\b(careers?|recruit(ing|ment|ers?)|talent|hr|jobs?|team|hiring|no-?reply|notifications?)\\b", "").replaceAll("\\s+", " ").trim();
        if (display.length() >= 2) return display.length() > 200 ? display.substring(0, 200) : display;
        Matcher m = Pattern.compile("@([A-Za-z0-9.-]+)").matcher(sender);
        if (m.find()) { String[] p = m.group(1).split("\\."); if (p.length >= 2) { String c = p[p.length - 2]; return c.substring(0, 1).toUpperCase() + c.substring(1); } }
        return null;
    }

    static LocalDate findDate(String text) {
        try {
            Matcher m = ISO.matcher(text); if (m.find()) return LocalDate.of(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
            m = DMY.matcher(text); if (m.find()) return LocalDate.of(Integer.parseInt(m.group(3)), month(m.group(2)), Integer.parseInt(m.group(1)));
            m = MDY.matcher(text); if (m.find()) return LocalDate.of(Integer.parseInt(m.group(3)), month(m.group(1)), Integer.parseInt(m.group(2)));
        } catch (Exception ignored) {}
        return null;
    }
    static LocalTime findTime(String text) {
        Matcher m = TIME.matcher(text);
        if (!m.find()) return null;
        try {
            int h = Integer.parseInt(m.group(1)) % 12; if (m.group(3).equalsIgnoreCase("pm")) h += 12;
            return LocalTime.of(h, m.group(2) == null ? 0 : Integer.parseInt(m.group(2)));
        } catch (Exception e) { return null; }
    }
    private static int month(String name) { for (int i = 0; i < 12; i++) if (MONTHS[i].equalsIgnoreCase(name)) return i + 1; throw new IllegalArgumentException(); }
}
