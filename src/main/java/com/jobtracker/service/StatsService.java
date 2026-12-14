package com.jobtracker.service;

import com.jobtracker.domain.*;
import com.jobtracker.repository.*;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/**
 * Dashboard and analytics, always derived from the live tables. Definitions:
 *  - Application metrics count each APPLICATION once and exclude SAVED jobs and archived records.
 *  - Interviews = applications with >= 1 interview record; Interview rounds = interview records.
 *  - Pending = APPLIED, ASSESSMENT, INTERVIEW, AWAITING_RESPONSE. Offers = OFFER_RECEIVED/ACCEPTED/DECLINED.
 */
@Service
public class StatsService {
    private static final Set<AppStatus> PENDING = EnumSet.of(AppStatus.APPLIED, AppStatus.ASSESSMENT, AppStatus.INTERVIEW, AppStatus.AWAITING_RESPONSE);
    private static final Set<AppStatus> OFFERS = EnumSet.of(AppStatus.OFFER_RECEIVED, AppStatus.OFFER_ACCEPTED, AppStatus.OFFER_DECLINED);

    private final JobApplicationRepository apps; private final InterviewRepository interviews; private final EmailDetectionRepository detections;
    private final ImportedEmailRepository emails; private final ApplicationEventRepository events; private final Views views;

    public StatsService(JobApplicationRepository apps, InterviewRepository interviews, EmailDetectionRepository detections,
                        ImportedEmailRepository emails, ApplicationEventRepository events, Views views) {
        this.apps = apps; this.interviews = interviews; this.detections = detections; this.emails = emails; this.events = events; this.views = views;
    }

    private List<JobApplication> submitted(Long uid, LocalDate from, LocalDate to) {
        return apps.findByUserIdAndArchivedFalse(uid).stream().filter(a -> a.getStatus() != AppStatus.SAVED).filter(a -> {
            LocalDate d = a.getApplicationDate() != null ? a.getApplicationDate() : a.getCreatedAt().atZone(ZoneOffset.UTC).toLocalDate();
            return (from == null || !d.isBefore(from)) && (to == null || !d.isAfter(to));
        }).collect(Collectors.toList());
    }
    private static String month(JobApplication a) {
        LocalDate d = a.getApplicationDate() != null ? a.getApplicationDate() : a.getCreatedAt().atZone(ZoneOffset.UTC).toLocalDate();
        return YearMonth.from(d).toString();
    }
    private static <T> Map<String, Long> count(Collection<T> items, java.util.function.Function<T, String> key) {
        Map<String, Long> m = new TreeMap<>();
        for (T t : items) { String k = key.apply(t); m.merge(k == null || k.isBlank() ? "Unspecified" : k, 1L, Long::sum); }
        return m;
    }
    private static Double pct(long num, long den) { return den == 0 ? null : Math.round(num * 1000.0 / den) / 10.0; }

    public Map<String, Object> dashboard(Long uid, LocalDate from, LocalDate to) {
        List<JobApplication> list = submitted(uid, from, to);
        Set<Long> ids = list.stream().map(JobApplication::getId).collect(Collectors.toSet());
        List<Interview> its = interviews.findByUserIdOrderByStartsAtAsc(uid).stream().filter(i -> ids.contains(i.getApplicationId())).toList();
        long withInterview = its.stream().map(Interview::getApplicationId).distinct().count();
        Map<Long, JobApplication> byId = list.stream().collect(Collectors.toMap(JobApplication::getId, a -> a));
        Instant now = Instant.now();

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("totalApplications", list.size());
        m.put("interviews", withInterview);
        m.put("interviewRounds", its.size());
        m.put("rejected", list.stream().filter(a -> a.getStatus() == AppStatus.REJECTED).count());
        m.put("pending", list.stream().filter(a -> PENDING.contains(a.getStatus())).count());
        m.put("offers", list.stream().filter(a -> OFFERS.contains(a.getStatus())).count());
        m.put("statusCounts", count(list, a -> a.getStatus().name()));
        m.put("overTime", count(list, StatsService::month));
        Map<String, Long> prog = new LinkedHashMap<>();
        prog.put("Scheduled", its.stream().filter(i -> i.getStatus() == InterviewStatus.SCHEDULED).count());
        prog.put("Completed", its.stream().filter(i -> i.getStatus() == InterviewStatus.COMPLETED).count());
        prog.put("Cancelled", its.stream().filter(i -> i.getStatus() == InterviewStatus.CANCELLED).count());
        prog.put("Passed", its.stream().filter(i -> i.getOutcome() == InterviewOutcome.PASSED).count());
        prog.put("Failed", its.stream().filter(i -> i.getOutcome() == InterviewOutcome.FAILED).count());
        m.put("interviewProgress", prog);
        m.put("upcomingInterviews", interviews.findByUserIdOrderByStartsAtAsc(uid).stream()
            .filter(i -> i.getStatus() == InterviewStatus.SCHEDULED && i.getStartsAt().isAfter(now))
            .map(i -> { JobApplication a = apps.findByIdAndUserId(i.getApplicationId(), uid).orElse(null);
                        return views.of(i, "company", a == null ? null : a.getCompany(), "role", a == null ? null : a.getRole()); })
            .limit(5).collect(Collectors.toList()));
        List<EmailDetection> ds = detections.findByUserIdOrderByCreatedAtDesc(uid);
        m.put("pendingReviews", ds.stream().filter(d -> d.getStatus() == ReviewStatus.NEEDS_REVIEW || d.getStatus() == ReviewStatus.CORRECTED).count());
        m.put("recentDetections", ds.stream().limit(5).map(d -> {
            ImportedEmail e = emails.findById(d.getImportedEmailId()).orElse(null);
            return views.of(d, "subject", e == null ? null : e.getSubject(), "receivedAt", e == null ? null : e.getReceivedAt()); }).collect(Collectors.toList()));
        return m;
    }

    public List<Map<String, Object>> activity(Long uid) {
        return events.findTop15ByUserIdOrderByOccurredAtDesc(uid).stream().map(e -> {
            JobApplication a = apps.findByIdAndUserId(e.getApplicationId(), uid).orElse(null);
            return views.of(e, "company", a == null ? null : a.getCompany(), "role", a == null ? null : a.getRole());
        }).collect(Collectors.toList());
    }

    public Map<String, Object> analytics(Long uid, LocalDate from, LocalDate to) {
        List<JobApplication> list = submitted(uid, from, to);
        Set<Long> ids = list.stream().map(JobApplication::getId).collect(Collectors.toSet());
        List<Interview> its = interviews.findByUserIdOrderByStartsAtAsc(uid).stream().filter(i -> ids.contains(i.getApplicationId())).toList();
        Set<Long> interviewed = its.stream().map(Interview::getApplicationId).collect(Collectors.toSet());
        long total = list.size(), rejected = list.stream().filter(a -> a.getStatus() == AppStatus.REJECTED).count();
        long offers = list.stream().filter(a -> OFFERS.contains(a.getStatus())).count();
        long offersAfterInterview = list.stream().filter(a -> OFFERS.contains(a.getStatus()) && interviewed.contains(a.getId())).count();
        Map<Long, Long> roundsPerApp = its.stream().collect(Collectors.groupingBy(Interview::getApplicationId, Collectors.counting()));
        Map<String, Long> roundsDist = new TreeMap<>();
        roundsPerApp.values().forEach(n -> roundsDist.merge(n + (n == 1 ? " round" : " rounds"), 1L, Long::sum));

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("totalApplications", total);
        m.put("applicationsPerMonth", count(list, StatsService::month));
        m.put("interviewInvitationRate", pct(interviewed.size(), total));      // % of applications that got >= 1 interview
        m.put("rejectionRate", pct(rejected, total));
        m.put("offerRate", pct(offers, total));
        m.put("interviewConversion", pct(offersAfterInterview, interviewed.size()));   // % of interviewed applications that reached an offer
        m.put("byStatus", count(list, a -> a.getStatus().name()));
        m.put("byJobType", count(list, JobApplication::getJobType));
        m.put("bySource", count(list, JobApplication::getSource));
        m.put("interviewRounds", its.size());
        m.put("interviewRoundsDistribution", roundsDist);
        m.put("averageRoundsPerInterviewedApplication", interviewed.isEmpty() ? null : Math.round(its.size() * 10.0 / interviewed.size()) / 10.0);
        return m;
    }
}
