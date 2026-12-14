package com.jobtracker.service;

import com.jobtracker.common.ApiException;
import com.jobtracker.domain.*;
import com.jobtracker.repository.*;
import com.jobtracker.service.ApplicationWorkflowService.AppInput;
import com.jobtracker.service.ApplicationWorkflowService.InterviewInput;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Human-in-the-loop review of AI detections. Nothing here changes an application until confirm() is called. */
@Service
public class EmailReviewService {
    public record ReviewInput(Boolean jobRelated, EmailEventType eventType, String company, String role, LocalDate applicationDate,
                              LocalDate interviewDate, LocalTime interviewTime, String timezone, String roundName, String mode,
                              String meetingLink, String location, String offerInfo, LocalDate responseDeadline, LocalDate followUpDate,
                              InterviewOutcome interviewOutcome, Long linkedApplicationId, Boolean createNewApplication) {}

    private final EmailDetectionRepository detections; private final ImportedEmailRepository emails;
    private final JobApplicationRepository apps; private final InterviewRepository interviews; private final ApplicationWorkflowService wf;

    public EmailReviewService(EmailDetectionRepository detections, ImportedEmailRepository emails, JobApplicationRepository apps,
                              InterviewRepository interviews, ApplicationWorkflowService wf) {
        this.detections = detections; this.emails = emails; this.apps = apps; this.interviews = interviews; this.wf = wf;
    }

    public EmailDetection detection(Long userId, Long id) { return detections.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Detection")); }

    /** Save Corrections: stores edits only. No application, interview or calendar change. */
    @Transactional
    public EmailDetection saveCorrections(Long userId, Long id, ReviewInput in) {
        EmailDetection d = detection(userId, id);
        applyCorrections(d, in);
        if (d.getStatus() == ReviewStatus.NEEDS_REVIEW) d.setStatus(ReviewStatus.CORRECTED);
        return detections.save(d);
    }

    @Transactional
    public EmailDetection reject(Long userId, Long id) { return setStatus(userId, id, ReviewStatus.REJECTED); }
    @Transactional
    public EmailDetection ignore(Long userId, Long id) { return setStatus(userId, id, ReviewStatus.IGNORED); }

    private EmailDetection setStatus(Long userId, Long id, ReviewStatus s) {
        EmailDetection d = detection(userId, id);
        if (d.getStatus() == ReviewStatus.CONFIRMED) throw ApiException.conflict("This detection is already confirmed");
        d.setStatus(s); d.setReviewedAt(Instant.now());
        return detections.save(d);
    }

    /** Link to Existing Application: records the link only; the workflow runs on Confirm. */
    @Transactional
    public EmailDetection link(Long userId, Long id, Long applicationId) {
        EmailDetection d = detection(userId, id);
        wf.app(userId, applicationId);                       // ownership check
        d.setLinkedApplicationId(applicationId);
        if (d.getStatus() == ReviewStatus.NEEDS_REVIEW) d.setStatus(ReviewStatus.CORRECTED);
        return detections.save(d);
    }

    /** Confirm & Save — all-or-nothing. Calling it twice returns the first result without side effects. */
    @Transactional
    public EmailDetection confirm(Long userId, Long id, ReviewInput in) {
        EmailDetection d = detection(userId, id);
        if (d.getStatus() == ReviewStatus.CONFIRMED) return d;                       // idempotent
        applyCorrections(d, in);
        if (!d.isJobRelated() || d.getEventType() == EmailEventType.NOT_JOB_RELATED)
            throw ApiException.bad("This email is marked as not job-related. Use Reject or Ignore instead.");
        ImportedEmail mail = emails.findById(d.getImportedEmailId()).orElseThrow(() -> ApiException.notFound("Email"));
        JobApplication a = resolveApplication(userId, d, in, mail);
        ZoneIdHolder z = new ZoneIdHolder(d.getTimezone() != null ? d.getTimezone() : wf.zone(userId).getId());
        String subject = mail.getSubject() == null ? "email" : mail.getSubject();

        switch (d.getEventType()) {
            case APPLICATION_CONFIRMATION -> wf.transition(userId, a, a.getStatus() == AppStatus.SAVED ? AppStatus.APPLIED : a.getStatus(),
                "CONFIRMATION_EMAIL", "Application confirmation received", subject, d.getId());
            case ASSESSMENT_INVITATION -> {
                boolean early = EnumSet.of(AppStatus.SAVED, AppStatus.APPLIED, AppStatus.AWAITING_RESPONSE).contains(a.getStatus());
                wf.transition(userId, a, early ? AppStatus.ASSESSMENT : a.getStatus(), "ASSESSMENT_RECEIVED", "Assessment invitation received", subject, d.getId());
                if (d.getFollowUpDate() != null) wf.setFollowUp(userId, a, d.getFollowUpDate());
            }
            case INTERVIEW_INVITATION -> {
                requireSchedule(d);
                wf.addInterview(userId, a.getId(), new InterviewInput(d.getRoundName(), d.getInterviewDate(), d.getInterviewTime(), z.id,
                    d.getMode(), d.getMeetingLink(), d.getLocation(), InterviewStatus.SCHEDULED, InterviewOutcome.AWAITING_RESULT, null), d.getId());
            }
            case INTERVIEW_RESCHEDULE -> {
                requireSchedule(d);
                Optional<Interview> target = findTarget(userId, a, d.getRoundName(), true);
                InterviewInput input = new InterviewInput(d.getRoundName(), d.getInterviewDate(), d.getInterviewTime(), z.id, d.getMode(),
                    d.getMeetingLink(), d.getLocation(), InterviewStatus.SCHEDULED, null, null);
                if (target.isPresent()) wf.updateInterview(userId, target.get().getId(), input);
                else wf.addInterview(userId, a.getId(), input, d.getId());
            }
            case INTERVIEW_CANCELLATION -> {
                Optional<Interview> target = findTarget(userId, a, d.getRoundName(), true);
                if (target.isPresent()) wf.updateInterview(userId, target.get().getId(),
                    new InterviewInput(null, null, null, null, null, null, null, InterviewStatus.CANCELLED, null, null));
                else wf.addEvent(userId, a.getId(), "INTERVIEW_CANCELLED", "Interview cancellation received", subject, d.getId());
            }
            case INTERVIEW_RESULT -> {
                if (d.getInterviewOutcome() == null || d.getInterviewOutcome() == InterviewOutcome.AWAITING_RESULT) throw ApiException.bad("Choose the interview outcome (Passed or Failed) before confirming");
                Optional<Interview> target = findTarget(userId, a, d.getRoundName(), false);
                if (target.isPresent()) wf.updateInterview(userId, target.get().getId(),
                    new InterviewInput(null, null, null, null, null, null, null, InterviewStatus.COMPLETED, d.getInterviewOutcome(), null));
                else wf.addEvent(userId, a.getId(), "INTERVIEW_RESULT", "Interview result received: " + d.getInterviewOutcome(), subject, d.getId());
            }
            case REJECTION -> wf.transition(userId, a, AppStatus.REJECTED, "REJECTION_RECEIVED", "Rejection received", subject, d.getId());
            case OFFER -> wf.recordOffer(userId, a, d.getOfferInfo(), d.getResponseDeadline(), d.getId());
            case OFFER_ACCEPTANCE -> wf.transition(userId, a, AppStatus.OFFER_ACCEPTED, "OFFER_ACCEPTED", "Offer accepted", subject, d.getId());
            case OFFER_DECLINE -> wf.transition(userId, a, AppStatus.OFFER_DECLINED, "OFFER_DECLINED", "Offer declined", subject, d.getId());
            case ADDITIONAL_INFO_REQUEST -> {
                wf.transition(userId, a, a.getStatus(), "EMAIL_RECEIVED", "Additional information requested", subject, d.getId());
                if (d.getFollowUpDate() != null) wf.setFollowUp(userId, a, d.getFollowUpDate());
            }
            default -> wf.transition(userId, a, a.getStatus(), "EMAIL_RECEIVED", "Job-related email received", subject, d.getId());
        }
        d.setLinkedApplicationId(a.getId()); d.setStatus(ReviewStatus.CONFIRMED); d.setReviewedAt(Instant.now());
        return detections.save(d);
    }

    /** Candidate applications for the review screen: same company (case-insensitive), best matches first. */
    public List<Map<String, Object>> candidates(Long userId, EmailDetection d) {
        return apps.findByUserIdAndArchivedFalse(userId).stream()
            .filter(a -> d.getCompany() != null && a.getCompany().equalsIgnoreCase(d.getCompany().trim()))
            .sorted(Comparator.comparing((JobApplication a) -> !same(a.getRole(), d.getRole())).thenComparing(JobApplication::getId))
            .map(a -> Map.<String, Object>of("id", a.getId(), "company", a.getCompany(), "role", a.getRole(),
                "status", a.getStatus(), "exactRoleMatch", same(a.getRole(), d.getRole())))
            .collect(Collectors.toList());
    }

    // ------------------------------------------------------------------ internals
    private JobApplication resolveApplication(Long userId, EmailDetection d, ReviewInput in, ImportedEmail mail) {
        Long linked = in != null && in.linkedApplicationId() != null ? in.linkedApplicationId() : d.getLinkedApplicationId();
        if (linked != null) return wf.app(userId, linked);
        if (in != null && Boolean.TRUE.equals(in.createNewApplication())) {
            if (blank(d.getCompany()) || blank(d.getRole())) throw ApiException.bad("Company and role are required to create a new application");
            LocalDate appDate = d.getApplicationDate() != null ? d.getApplicationDate()
                : (mail.getReceivedAt() == null ? null : mail.getReceivedAt().atZone(wf.zone(userId)).toLocalDate());
            return wf.createApplication(userId, new AppInput(d.getCompany(), d.getRole(), appDate, null, AppStatus.APPLIED, d.getLocation(),
                null, "Email", null, null, null, null, null, null, null, null, null));
        }
        List<Map<String, Object>> cands = candidates(userId, d);
        List<Map<String, Object>> exact = cands.stream().filter(c -> Boolean.TRUE.equals(c.get("exactRoleMatch"))).toList();
        if (exact.size() == 1 && !blank(d.getRole())) return wf.app(userId, (Long) exact.get(0).get("id"));
        // ambiguous or none: never guess — ask the user
        throw new ApiException(HttpStatus.CONFLICT, cands.isEmpty()
            ? "No matching application found. Link an existing application or choose to create a new one."
            : "Several or partial matches found. Please choose the correct application.", Map.of("candidates", cands));
    }

    private Optional<Interview> findTarget(Long userId, JobApplication a, String round, boolean scheduledOnly) {
        List<Interview> list = interviews.findByApplicationIdAndUserIdOrderByStartsAtAsc(a.getId(), userId).stream()
            .filter(i -> !scheduledOnly || i.getStatus() == InterviewStatus.SCHEDULED).collect(Collectors.toList());
        if (list.isEmpty()) return Optional.empty();
        if (!blank(round)) {
            List<Interview> byRound = list.stream().filter(i -> round.trim().equalsIgnoreCase(i.getRoundName())).toList();
            if (byRound.size() == 1) return Optional.of(byRound.get(0));
        }
        if (list.size() == 1) return Optional.of(list.get(0));
        throw ApiException.conflict("Several interviews match. Set the Interview Round to the exact round name, then confirm again.");
    }

    private void requireSchedule(EmailDetection d) {
        if (d.getInterviewDate() == null || d.getInterviewTime() == null) throw ApiException.bad("Interview date and time are required. Fill them in from the email, then confirm.");
    }

    private void applyCorrections(EmailDetection d, ReviewInput in) {
        if (in == null) return;
        if (in.jobRelated() != null) { d.setJobRelated(in.jobRelated()); if (!in.jobRelated()) d.setEventType(EmailEventType.NOT_JOB_RELATED); }
        if (in.eventType() != null) { d.setEventType(in.eventType()); d.setJobRelated(in.eventType() != EmailEventType.NOT_JOB_RELATED); }
        if (in.company() != null) d.setCompany(clean(in.company(), 200));
        if (in.role() != null) d.setRole(clean(in.role(), 200));
        if (in.applicationDate() != null) d.setApplicationDate(in.applicationDate());
        if (in.interviewDate() != null) d.setInterviewDate(in.interviewDate());
        if (in.interviewTime() != null) d.setInterviewTime(in.interviewTime());
        if (in.timezone() != null) { if (!in.timezone().isBlank()) ApplicationWorkflowService.safeZone(in.timezone()); d.setTimezone(clean(in.timezone(), 64)); }
        if (in.roundName() != null) d.setRoundName(clean(in.roundName(), 100));
        if (in.mode() != null) d.setMode(clean(in.mode(), 20));
        if (in.meetingLink() != null) d.setMeetingLink(in.meetingLink().isBlank() ? null : ApplicationWorkflowService.safeUrl(in.meetingLink()));
        if (in.location() != null) d.setLocation(clean(in.location(), 255));
        if (in.offerInfo() != null) d.setOfferInfo(in.offerInfo().isBlank() ? null : in.offerInfo());
        if (in.responseDeadline() != null) d.setResponseDeadline(in.responseDeadline());
        if (in.followUpDate() != null) d.setFollowUpDate(in.followUpDate());
        if (in.interviewOutcome() != null) d.setInterviewOutcome(in.interviewOutcome());
        if (in.linkedApplicationId() != null) { wf.app(d.getUserId(), in.linkedApplicationId()); d.setLinkedApplicationId(in.linkedApplicationId()); }
    }
    private static String clean(String s, int max) { String t = s.trim(); return t.isEmpty() ? null : (t.length() > max ? t.substring(0, max) : t); }
    private static boolean same(String a, String b) { return a != null && b != null && a.trim().equalsIgnoreCase(b.trim()); }
    private static boolean blank(String s) { return s == null || s.isBlank(); }
    private record ZoneIdHolder(String id) {}
}
