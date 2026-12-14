package com.jobtracker.service;

import com.jobtracker.common.ApiException;
import com.jobtracker.domain.*;
import com.jobtracker.repository.*;
import java.time.*;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * THE single place where applications, interviews, timeline events and calendar entries change.
 * Manual UI actions and confirmed Gmail detections both call these methods, so behaviour is identical.
 * Every method takes the acting userId explicitly and enforces ownership via findByIdAndUserId.
 */
@Service
public class ApplicationWorkflowService {
    public record AppInput(String company, String role, LocalDate applicationDate, String jobLink, AppStatus status,
                           String location, String jobType, String source, String salary, String currency,
                           String jobDescription, String notes, LocalDate followUpDate, String tags, Boolean archived,
                           String offerDetails, LocalDate offerDeadline) {}
    public record InterviewInput(String roundName, LocalDate interviewDate, LocalTime interviewTime, String timezone,
                                 String mode, String meetingLink, String location, InterviewStatus status,
                                 InterviewOutcome outcome, String notes) {}

    private static final Set<AppStatus> BEFORE_INTERVIEW = Set.of(AppStatus.SAVED, AppStatus.APPLIED, AppStatus.ASSESSMENT, AppStatus.AWAITING_RESPONSE);

    private final JobApplicationRepository apps; private final ApplicationEventRepository events;
    private final InterviewRepository interviews; private final CalendarEventRepository calendar;
    private final UserPreferencesRepository prefs;

    public ApplicationWorkflowService(JobApplicationRepository apps, ApplicationEventRepository events, InterviewRepository interviews,
                                      CalendarEventRepository calendar, UserPreferencesRepository prefs) {
        this.apps = apps; this.events = events; this.interviews = interviews; this.calendar = calendar; this.prefs = prefs;
    }

    // ---------------------------------------------------------------- lookups (ownership enforced)
    public JobApplication app(Long userId, Long id) { return apps.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Application")); }
    public Interview interview(Long userId, Long id) { return interviews.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Interview")); }
    public ZoneId zone(Long userId) {
        return prefs.findByUserId(userId).map(p -> safeZone(p.getTimezone())).orElse(ZoneOffset.UTC);
    }
    public static ZoneId safeZone(String tz) {
        try { return tz == null || tz.isBlank() ? ZoneOffset.UTC : ZoneId.of(tz); } catch (Exception e) { throw ApiException.bad("Unknown timezone: " + tz); }
    }

    // ---------------------------------------------------------------- applications
    @Transactional
    public JobApplication createApplication(Long userId, AppInput in) {
        if (blank(in.company()) || blank(in.role())) throw ApiException.bad("Company and role are required");
        JobApplication a = new JobApplication();
        a.setUserId(userId);
        a.setStatus(in.status() == null ? AppStatus.APPLIED : in.status());
        apply(a, in);
        if (a.getApplicationDate() == null && a.getStatus() != AppStatus.SAVED) a.setApplicationDate(LocalDate.now(zone(userId)));
        a = apps.save(a);
        addEvent(userId, a.getId(), "APPLICATION_SUBMITTED", a.getStatus() == AppStatus.SAVED ? "Job saved" : "Application added",
                 a.getCompany() + " – " + a.getRole(), null);
        syncDateEvent(a, "FOLLOW_UP", a.getFollowUpDate(), "Follow up: " + a.getCompany());
        syncDateEvent(a, "OFFER_DEADLINE", a.getOfferDeadline(), "Offer response due: " + a.getCompany());
        return a;
    }

    /** PUT and PATCH: only non-null input fields are applied. */
    @Transactional
    public JobApplication updateApplication(Long userId, Long id, AppInput in) {
        JobApplication a = app(userId, id);
        AppStatus old = a.getStatus();
        if (in.company() != null && in.company().isBlank() || in.role() != null && in.role().isBlank()) throw ApiException.bad("Company and role cannot be empty");
        apply(a, in);
        a = apps.save(a);
        if (in.status() != null && in.status() != old)
            addEvent(userId, id, "STATUS_CHANGED", "Status changed to " + label(in.status()), "From " + label(old), null);
        syncDateEvent(a, "FOLLOW_UP", a.getFollowUpDate(), "Follow up: " + a.getCompany());
        syncDateEvent(a, "OFFER_DEADLINE", a.getOfferDeadline(), "Offer response due: " + a.getCompany());
        if (a.isArchived()) cancelAppCalendar(a);
        return a;
    }

    @Transactional
    public void deleteApplication(Long userId, Long id) { apps.delete(app(userId, id)); }   // DB cascades timeline, interviews, calendar

    @Transactional
    public void addNote(Long userId, Long appId, String text) {
        if (blank(text)) throw ApiException.bad("Note is empty");
        app(userId, appId);
        addEvent(userId, appId, "NOTE_ADDED", "Note", text.length() > 1000 ? text.substring(0, 1000) : text, null);
    }

    /** Status change driven by a workflow event (email confirmation etc.). Idempotent per detection. */
    @Transactional
    public void transition(Long userId, JobApplication a, AppStatus to, String eventType, String title, String desc, Long detectionId) {
        if (detectionId != null && events.existsByDetectionIdAndEventType(detectionId, eventType)) return;
        if (a.getStatus() != to) { a.setStatus(to); apps.save(a); }
        addEvent(userId, a.getId(), eventType, title, desc, detectionId);
    }

    @Transactional
    public void recordOffer(Long userId, JobApplication a, String details, LocalDate deadline, Long detectionId) {
        if (details != null && !details.isBlank()) a.setOfferDetails(details);
        if (deadline != null) a.setOfferDeadline(deadline);
        transition(userId, a, AppStatus.OFFER_RECEIVED, "OFFER_RECEIVED", "Offer received", details, detectionId);
        syncDateEvent(a, "OFFER_DEADLINE", a.getOfferDeadline(), "Offer response due: " + a.getCompany());
    }

    @Transactional
    public void setFollowUp(Long userId, JobApplication a, LocalDate date) {
        a.setFollowUpDate(date); apps.save(a);
        syncDateEvent(a, "FOLLOW_UP", date, "Follow up: " + a.getCompany());
        addEvent(userId, a.getId(), "FOLLOW_UP_SET", "Follow-up set for " + date, null, null);
    }

    // ---------------------------------------------------------------- interviews
    /** Idempotent: the same application + start instant never produces two interviews. */
    @Transactional
    public Interview addInterview(Long userId, Long appId, InterviewInput in, Long detectionId) {
        JobApplication a = app(userId, appId);
        if (in.interviewDate() == null || in.interviewTime() == null) throw ApiException.bad("Interview date and time are required");
        String tz = blank(in.timezone()) ? zone(userId).getId() : in.timezone();
        Instant startsAt = startsAt(in.interviewDate(), in.interviewTime(), tz);
        for (Interview existing : interviews.findByApplicationIdAndUserIdOrderByStartsAtAsc(appId, userId))
            if (existing.getStartsAt().equals(startsAt) && existing.getStatus() != InterviewStatus.CANCELLED) return existing;
        Interview i = new Interview();
        i.setUserId(userId); i.setApplicationId(appId); i.setSourceDetectionId(detectionId);
        fill(i, in, tz, startsAt);
        if (blank(i.getRoundName())) i.setRoundName("Round " + (interviews.findByApplicationIdAndUserIdOrderByStartsAtAsc(appId, userId).size() + 1));
        i = interviews.save(i);
        if (BEFORE_INTERVIEW.contains(a.getStatus())) { a.setStatus(AppStatus.INTERVIEW); apps.save(a); }
        addEvent(userId, appId, "INTERVIEW_SCHEDULED", "Interview scheduled: " + i.getRoundName(), when(i), detectionId);
        syncInterviewCalendar(i, a);
        return i;
    }

    @Transactional
    public Interview updateInterview(Long userId, Long id, InterviewInput in) {
        Interview i = interview(userId, id);
        JobApplication a = app(userId, i.getApplicationId());
        Instant oldStart = i.getStartsAt(); InterviewStatus oldStatus = i.getStatus(); InterviewOutcome oldOutcome = i.getOutcome();
        LocalDate d = in.interviewDate() != null ? in.interviewDate() : i.getInterviewDate();
        LocalTime t = in.interviewTime() != null ? in.interviewTime() : i.getInterviewTime();
        String tz = !blank(in.timezone()) ? in.timezone() : i.getTimezone();
        fill(i, in, tz, startsAt(d, t, tz));
        i = interviews.save(i);
        if (!i.getStartsAt().equals(oldStart)) {            // reschedule: SAME calendar row is moved, none is duplicated
            i.setReminderSent(false); interviews.save(i);
            addEvent(userId, a.getId(), "INTERVIEW_RESCHEDULED", "Interview rescheduled: " + i.getRoundName(), when(i), null);
        }
        if (i.getStatus() != oldStatus) {
            if (i.getStatus() == InterviewStatus.CANCELLED) addEvent(userId, a.getId(), "INTERVIEW_CANCELLED", "Interview cancelled: " + i.getRoundName(), null, null);
            if (i.getStatus() == InterviewStatus.COMPLETED) addEvent(userId, a.getId(), "INTERVIEW_COMPLETED", "Interview completed: " + i.getRoundName(), null, null);
        }
        if (i.getOutcome() != oldOutcome && i.getOutcome() != InterviewOutcome.AWAITING_RESULT)
            addEvent(userId, a.getId(), "INTERVIEW_RESULT", "Interview result: " + i.getRoundName(), i.getOutcome().name(), null);
        syncInterviewCalendar(i, a);
        return i;
    }

    @Transactional
    public void deleteInterview(Long userId, Long id) {
        Interview i = interview(userId, id);
        addEvent(userId, i.getApplicationId(), "INTERVIEW_CANCELLED", "Interview removed: " + i.getRoundName(), null, null);
        interviews.delete(i);                                // calendar row is removed by FK cascade
    }

    void syncInterviewCalendar(Interview i, JobApplication a) {
        CalendarEvent ev = calendar.findByInterviewId(i.getId()).orElseGet(CalendarEvent::new);
        ev.setUserId(i.getUserId()); ev.setType("INTERVIEW"); ev.setApplicationId(a.getId()); ev.setInterviewId(i.getId());
        ev.setTitle("Interview: " + a.getCompany() + " – " + a.getRole() + (blank(i.getRoundName()) ? "" : " (" + i.getRoundName() + ")"));
        ev.setDescription(i.getMode() == null ? null : i.getMode());
        ev.setStartsAt(i.getStartsAt()); ev.setEndsAt(i.getStartsAt().plus(Duration.ofHours(1)));
        ev.setAllDay(false); ev.setTimezone(i.getTimezone());
        ev.setStatus(i.getStatus() == InterviewStatus.CANCELLED ? "CANCELLED" : "ACTIVE");   // history kept, entry hidden from active views
        calendar.save(ev);
    }

    // ---------------------------------------------------------------- calendar helpers (date-based)
    /** Creates/moves/cancels the single FOLLOW_UP or OFFER_DEADLINE entry of an application. */
    void syncDateEvent(JobApplication a, String type, LocalDate date, String title) {
        var existing = calendar.findFirstByApplicationIdAndTypeAndStatus(a.getId(), type, "ACTIVE");
        if (date == null) { existing.ifPresent(e -> { e.setStatus("CANCELLED"); calendar.save(e); }); return; }
        ZoneId z = zone(a.getUserId());
        CalendarEvent ev = existing.orElseGet(CalendarEvent::new);
        ev.setUserId(a.getUserId()); ev.setApplicationId(a.getId()); ev.setType(type); ev.setTitle(title);
        ev.setAllDay(true); ev.setEventDate(date); ev.setTimezone(z.getId()); ev.setStartsAt(date.atStartOfDay(z).toInstant()); ev.setStatus("ACTIVE");
        calendar.save(ev);
    }
    private void cancelAppCalendar(JobApplication a) {
        for (CalendarEvent e : calendar.findByApplicationIdAndUserIdOrderByStartsAtAsc(a.getId(), a.getUserId())) { e.setStatus("CANCELLED"); calendar.save(e); }
    }

    public void addEvent(Long userId, Long appId, String type, String title, String desc, Long detectionId) {
        ApplicationEvent e = new ApplicationEvent();
        e.setUserId(userId); e.setApplicationId(appId); e.setEventType(type); e.setTitle(title);
        e.setDescription(desc == null ? null : (desc.length() > 1000 ? desc.substring(0, 1000) : desc)); e.setDetectionId(detectionId);
        events.save(e);
    }

    // ---------------------------------------------------------------- internals
    private void apply(JobApplication a, AppInput in) {
        if (in.company() != null) a.setCompany(trim(in.company(), 200));
        if (in.role() != null) a.setRole(trim(in.role(), 200));
        if (in.applicationDate() != null) a.setApplicationDate(in.applicationDate());
        if (in.jobLink() != null) a.setJobLink(safeUrl(in.jobLink()));
        if (in.status() != null) a.setStatus(in.status());
        if (in.location() != null) a.setLocation(trim(in.location(), 200));
        if (in.jobType() != null) a.setJobType(trim(in.jobType(), 40));
        if (in.source() != null) a.setSource(trim(in.source(), 80));
        if (in.salary() != null) a.setSalary(trim(in.salary(), 60));
        if (in.currency() != null) a.setCurrency(trim(in.currency(), 10));
        if (in.jobDescription() != null) a.setJobDescription(in.jobDescription());
        if (in.notes() != null) a.setNotes(in.notes());
        if (in.followUpDate() != null) a.setFollowUpDate(in.followUpDate());
        if (in.tags() != null) a.setTags(trim(in.tags(), 255));
        if (in.archived() != null) a.setArchived(in.archived());
        if (in.offerDetails() != null) a.setOfferDetails(in.offerDetails());
        if (in.offerDeadline() != null) a.setOfferDeadline(in.offerDeadline());
    }
    private void fill(Interview i, InterviewInput in, String tz, Instant startsAt) {
        if (in.roundName() != null) i.setRoundName(trim(in.roundName(), 100));
        i.setInterviewDate(startsAt.atZone(safeZone(tz)).toLocalDate()); i.setInterviewTime(startsAt.atZone(safeZone(tz)).toLocalTime().withSecond(0).withNano(0));
        i.setTimezone(tz); i.setStartsAt(startsAt);
        if (in.mode() != null) i.setMode(trim(in.mode(), 20));
        if (in.meetingLink() != null) i.setMeetingLink(safeUrl(in.meetingLink()));
        if (in.location() != null) i.setLocation(trim(in.location(), 255));
        if (in.status() != null) i.setStatus(in.status());
        if (in.outcome() != null) i.setOutcome(in.outcome());
        if (in.notes() != null) i.setNotes(in.notes());
    }
    public static Instant startsAt(LocalDate d, LocalTime t, String tz) { return LocalDateTime.of(d, t).atZone(safeZone(tz)).toInstant(); }
    private static String when(Interview i) { return i.getInterviewDate() + " " + i.getInterviewTime() + " (" + i.getTimezone() + ")"; }
    private static String label(AppStatus s) { return s.name().replace('_', ' ').toLowerCase(); }
    private static boolean blank(String s) { return s == null || s.isBlank(); }
    private static String trim(String s, int max) { String t = s.trim(); return t.length() > max ? t.substring(0, max) : t; }
    /** Only http(s) links are stored: blocks javascript: URLs coming from users or e-mail content. */
    public static String safeUrl(String u) {
        if (u == null || u.isBlank()) return null;
        String t = u.trim();
        if (!t.matches("(?i)^https?://[^\\s<>\"']+$")) throw ApiException.bad("Links must start with http:// or https://");
        return t.length() > 1000 ? t.substring(0, 1000) : t;
    }
}
