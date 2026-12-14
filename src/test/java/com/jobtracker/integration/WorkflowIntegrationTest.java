package com.jobtracker.integration;

import static org.junit.jupiter.api.Assertions.*;

import com.jobtracker.common.ApiException;
import com.jobtracker.domain.*;
import com.jobtracker.repository.*;
import com.jobtracker.service.*;
import com.jobtracker.service.ApplicationWorkflowService.AppInput;
import com.jobtracker.service.ApplicationWorkflowService.InterviewInput;
import com.jobtracker.service.EmailReviewService.ReviewInput;
import jakarta.persistence.EntityManager;
import java.time.*;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/** Cross-module behaviour: one workflow service keeps applications, interviews, timeline, calendar, dashboard and analytics consistent. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class WorkflowIntegrationTest {
    @Autowired UserRepository users; @Autowired UserPreferencesRepository prefs; @Autowired ApplicationWorkflowService wf; @Autowired EmailReviewService review;
    @Autowired ImportedEmailRepository emails; @Autowired EmailDetectionRepository detections; @Autowired InterviewRepository interviews;
    @Autowired CalendarEventRepository calendar; @Autowired ApplicationEventRepository events; @Autowired StatsService stats; @Autowired JobApplicationRepository apps;
    @Autowired GmailIntegrationRepository integrations; @Autowired GmailService gmail; @Autowired CryptoService crypto; @Autowired EntityManager em;

    int seq = 0;
    User user() {
        User u = new User(); u.setEmail("u" + (++seq) + "-" + System.nanoTime() + "@test.dev"); u.setPasswordHash("x"); u.setFullName("Test User"); u.setStatus(UserStatus.ACTIVE);
        u = users.save(u);
        UserPreferences p = new UserPreferences(); p.setUserId(u.getId()); p.setTimezone("Asia/Kolkata"); prefs.save(p);
        return u;
    }
    EmailDetection detection(Long uid, EmailEventType type, String company, String role) {
        ImportedEmail m = new ImportedEmail(); m.setUserId(uid); m.setGmailMessageId("msg-" + System.nanoTime()); m.setSubject("Subject"); m.setSender("hr@x.com"); m.setReceivedAt(Instant.now()); m.setExcerpt("body");
        m = emails.save(m);
        EmailDetection d = new EmailDetection(); d.setUserId(uid); d.setImportedEmailId(m.getId()); d.setEventType(type); d.setCompany(company); d.setRole(role); d.setConfidence(0.9);
        return detections.save(d);
    }
    static ReviewInput createNew() { return new ReviewInput(null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, true); }
    static ReviewInput link(Long appId) { return new ReviewInput(null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, appId, null); }
    AppInput app(String company, String role) { return new AppInput(company, role, LocalDate.now(), null, AppStatus.APPLIED, null, "Full-time", "LinkedIn", null, null, null, null, null, null, null, null, null); }
    EmailDetection interviewDetection(Long uid) {
        EmailDetection d = detection(uid, EmailEventType.INTERVIEW_INVITATION, "ABC Technologies", "Java Developer");
        d.setInterviewDate(LocalDate.of(2026, 12, 15)); d.setInterviewTime(LocalTime.of(11, 0)); d.setTimezone("Asia/Kolkata"); d.setRoundName("Technical Round 1");
        return detections.save(d);
    }

    @Test void confirmedInterviewEmailUpdatesEveryModule() {
        User u = user(); EmailDetection d = interviewDetection(u.getId());
        EmailDetection done = review.confirm(u.getId(), d.getId(), createNew());

        assertEquals(ReviewStatus.CONFIRMED, done.getStatus());
        JobApplication a = wf.app(u.getId(), done.getLinkedApplicationId());
        assertEquals(AppStatus.INTERVIEW, a.getStatus());
        List<Interview> its = interviews.findByApplicationIdAndUserIdOrderByStartsAtAsc(a.getId(), u.getId());
        assertEquals(1, its.size());
        assertEquals(Instant.parse("2026-12-15T05:30:00Z"), its.get(0).getStartsAt());              // 11:00 IST
        CalendarEvent ev = calendar.findByInterviewId(its.get(0).getId()).orElseThrow();
        assertEquals("ACTIVE", ev.getStatus()); assertEquals(its.get(0).getStartsAt(), ev.getStartsAt()); assertEquals(a.getId(), ev.getApplicationId());
        assertTrue(events.findByApplicationIdAndUserIdOrderByOccurredAtDesc(a.getId(), u.getId()).stream().anyMatch(e -> e.getEventType().equals("INTERVIEW_SCHEDULED") && d.getId().equals(e.getDetectionId())));
        Map<String, Object> dash = stats.dashboard(u.getId(), null, null);
        assertEquals(1, dash.get("totalApplications")); assertEquals(1L, dash.get("interviews")); assertEquals(1, dash.get("interviewRounds") instanceof Integer ? 1 : ((Number) dash.get("interviewRounds")).intValue());
        assertEquals(100.0, stats.analytics(u.getId(), null, null).get("interviewInvitationRate"));
    }

    @Test void confirmingTwiceNeverDuplicates() {
        User u = user(); EmailDetection d = interviewDetection(u.getId());
        Long appId = review.confirm(u.getId(), d.getId(), createNew()).getLinkedApplicationId();
        review.confirm(u.getId(), d.getId(), createNew());
        assertEquals(1, interviews.findByApplicationIdAndUserIdOrderByStartsAtAsc(appId, u.getId()).size());
        assertEquals(1, apps.findByUserIdAndArchivedFalse(u.getId()).size());
        assertEquals(1, events.findByApplicationIdAndUserIdOrderByOccurredAtDesc(appId, u.getId()).stream().filter(e -> e.getEventType().equals("INTERVIEW_SCHEDULED")).count());
    }

    @Test void manualAndEmailInterviewsShareDuplicatePrevention() {
        User u = user(); JobApplication a = wf.createApplication(u.getId(), app("ABC Technologies", "Java Developer"));
        InterviewInput in = new InterviewInput("R1", LocalDate.of(2026, 12, 15), LocalTime.of(11, 0), "Asia/Kolkata", "ONLINE", null, null, null, null, null);
        Interview first = wf.addInterview(u.getId(), a.getId(), in, null), second = wf.addInterview(u.getId(), a.getId(), in, null);
        assertEquals(first.getId(), second.getId());
        assertEquals(1, interviews.findByUserIdOrderByStartsAtAsc(u.getId()).size());
    }

    @Test void rescheduleMovesTheSameCalendarEntryAndCancelKeepsHistory() {
        User u = user(); JobApplication a = wf.createApplication(u.getId(), app("ABC", "Dev"));
        Interview i = wf.addInterview(u.getId(), a.getId(), new InterviewInput("R1", LocalDate.of(2026, 12, 15), LocalTime.of(11, 0), "Asia/Kolkata", null, null, null, null, null, null), null);
        Long calId = calendar.findByInterviewId(i.getId()).orElseThrow().getId();
        wf.updateInterview(u.getId(), i.getId(), new InterviewInput(null, LocalDate.of(2026, 12, 18), LocalTime.of(15, 30), null, null, null, null, null, null, null));
        CalendarEvent moved = calendar.findByInterviewId(i.getId()).orElseThrow();
        assertEquals(calId, moved.getId());
        assertEquals(Instant.parse("2026-12-18T10:00:00Z"), moved.getStartsAt());
        wf.updateInterview(u.getId(), i.getId(), new InterviewInput(null, null, null, null, null, null, null, InterviewStatus.CANCELLED, null, null));
        assertEquals("CANCELLED", calendar.findByInterviewId(i.getId()).orElseThrow().getStatus());
        assertTrue(interviews.findById(i.getId()).isPresent());
        assertTrue(events.findByApplicationIdAndUserIdOrderByOccurredAtDesc(a.getId(), u.getId()).stream().anyMatch(e -> e.getEventType().equals("INTERVIEW_RESCHEDULED")));
    }

    @Test void rejectionEmailChangesStatusButCreatesNoCalendarEntry() {
        User u = user(); JobApplication a = wf.createApplication(u.getId(), app("Globex", "Analyst"));
        EmailDetection d = detection(u.getId(), EmailEventType.REJECTION, "Globex", "Analyst");
        review.confirm(u.getId(), d.getId(), link(a.getId()));
        assertEquals(AppStatus.REJECTED, wf.app(u.getId(), a.getId()).getStatus());
        assertTrue(calendar.findByApplicationIdAndUserIdOrderByStartsAtAsc(a.getId(), u.getId()).isEmpty());
        assertEquals(1L, stats.dashboard(u.getId(), null, null).get("rejected"));
    }

    @Test void offerEmailStoresDetailsAndDeadline() {
        User u = user(); JobApplication a = wf.createApplication(u.getId(), app("Initech", "Engineer"));
        EmailDetection d = detection(u.getId(), EmailEventType.OFFER, "Initech", "Engineer");
        d.setOfferInfo("INR 18 LPA"); d.setResponseDeadline(LocalDate.of(2026, 12, 30)); detections.save(d);
        review.confirm(u.getId(), d.getId(), link(a.getId()));
        JobApplication got = wf.app(u.getId(), a.getId());
        assertEquals(AppStatus.OFFER_RECEIVED, got.getStatus()); assertEquals("INR 18 LPA", got.getOfferDetails());
        assertTrue(calendar.findByApplicationIdAndUserIdOrderByStartsAtAsc(a.getId(), u.getId()).stream().anyMatch(c -> c.getType().equals("OFFER_DEADLINE")));
        EmailDetection acc = detection(u.getId(), EmailEventType.OFFER_ACCEPTANCE, "Initech", "Engineer");
        review.confirm(u.getId(), acc.getId(), link(a.getId()));
        assertEquals(AppStatus.OFFER_ACCEPTED, wf.app(u.getId(), a.getId()).getStatus());
        assertEquals(1, apps.findByUserIdAndArchivedFalse(u.getId()).size());     // acceptance is not a new application
    }

    @Test void ambiguousMatchAsksTheUserInsteadOfGuessing() {
        User u = user(); wf.createApplication(u.getId(), app("Acme", "Backend Dev")); wf.createApplication(u.getId(), app("Acme", "Frontend Dev"));
        EmailDetection d = detection(u.getId(), EmailEventType.REJECTION, "Acme", "Data Scientist");
        ApiException ex = assertThrows(ApiException.class, () -> review.confirm(u.getId(), d.getId(), null));
        assertEquals(409, ex.getStatus().value());
    }

    @Test void exactCompanyAndRoleMatchLinksAutomatically() {
        User u = user(); JobApplication a = wf.createApplication(u.getId(), app("Acme", "Backend Dev")); wf.createApplication(u.getId(), app("Acme", "Frontend Dev"));
        EmailDetection d = detection(u.getId(), EmailEventType.REJECTION, "acme", "backend dev");
        assertEquals(a.getId(), review.confirm(u.getId(), d.getId(), null).getLinkedApplicationId());
    }

    @Test void rejectAndSaveCorrectionsDoNotChangeApplications() {
        User u = user(); JobApplication a = wf.createApplication(u.getId(), app("Hooli", "SRE"));
        EmailDetection d = detection(u.getId(), EmailEventType.REJECTION, "Hooli", "SRE");
        review.saveCorrections(u.getId(), d.getId(), link(a.getId()));
        assertEquals(AppStatus.APPLIED, wf.app(u.getId(), a.getId()).getStatus());
        assertEquals(ReviewStatus.REJECTED, review.reject(u.getId(), d.getId()).getStatus());
        assertEquals(AppStatus.APPLIED, wf.app(u.getId(), a.getId()).getStatus());
    }

    @Test void savedJobsAreNotCountedAsApplications() {
        User u = user();
        wf.createApplication(u.getId(), new AppInput("Saved Co", "Dev", null, null, AppStatus.SAVED, null, null, null, null, null, null, null, null, null, null, null, null));
        wf.createApplication(u.getId(), app("Real Co", "Dev"));
        assertEquals(1, stats.dashboard(u.getId(), null, null).get("totalApplications"));
    }

    @Test void userCannotTouchAnotherUsersRecords() {
        User a = user(), b = user();
        JobApplication app = wf.createApplication(a.getId(), app("Secret Co", "Dev"));
        Interview i = wf.addInterview(a.getId(), app.getId(), new InterviewInput("R1", LocalDate.of(2026, 12, 15), LocalTime.of(10, 0), "UTC", null, null, null, null, null, null), null);
        EmailDetection d = detection(a.getId(), EmailEventType.REJECTION, "Secret Co", "Dev");
        assertEquals(404, assertThrows(ApiException.class, () -> wf.app(b.getId(), app.getId())).getStatus().value());
        assertEquals(404, assertThrows(ApiException.class, () -> wf.updateApplication(b.getId(), app.getId(), app("Hacked", "X"))).getStatus().value());
        assertEquals(404, assertThrows(ApiException.class, () -> wf.deleteApplication(b.getId(), app.getId())).getStatus().value());
        assertEquals(404, assertThrows(ApiException.class, () -> wf.interview(b.getId(), i.getId())).getStatus().value());
        assertEquals(404, assertThrows(ApiException.class, () -> wf.updateInterview(b.getId(), i.getId(), new InterviewInput("x", null, null, null, null, null, null, null, null, null))).getStatus().value());
        assertEquals(404, assertThrows(ApiException.class, () -> review.confirm(b.getId(), d.getId(), createNew())).getStatus().value());
        assertEquals(404, assertThrows(ApiException.class, () -> review.reject(b.getId(), d.getId())).getStatus().value());
        assertEquals(0, apps.findByUserIdAndArchivedFalse(b.getId()).size());
    }

    @Test void linkingToAnotherUsersApplicationIsRefused() {
        User a = user(), b = user();
        JobApplication theirs = wf.createApplication(a.getId(), app("Other", "Dev"));
        EmailDetection mine = detection(b.getId(), EmailEventType.REJECTION, "Other", "Dev");
        assertEquals(404, assertThrows(ApiException.class, () -> review.link(b.getId(), mine.getId(), theirs.getId())).getStatus().value());
    }

    @Test void deletingImportedEmailDataKeepsManualAndConfirmedRecords() {
        User u = user(); EmailDetection d = interviewDetection(u.getId());
        Long appId = review.confirm(u.getId(), d.getId(), createNew()).getLinkedApplicationId();
        emails.deleteByUserId(u.getId()); em.flush(); em.clear();
        assertTrue(apps.findById(appId).isPresent());
        assertEquals(1, interviews.findByApplicationIdAndUserIdOrderByStartsAtAsc(appId, u.getId()).size());
        assertTrue(detections.findByUserIdOrderByCreatedAtDesc(u.getId()).isEmpty());
    }

    @Test void disconnectingGmailRemovesCredentialsStopsSyncAndKeepsManualTracking() {
        User u = user();
        GmailIntegration g = new GmailIntegration(); g.setUserId(u.getId()); g.setStatus(GmailStatus.CONNECTED); g.setGoogleEmail("me@gmail.com"); g.setScope(GmailService.SCOPE);
        integrations.save(g);
        gmail.disconnect(u.getId());
        GmailIntegration after = integrations.findByUserId(u.getId()).orElseThrow();
        assertEquals(GmailStatus.DISCONNECTED, after.getStatus()); assertNull(after.getRefreshTokenEnc()); assertNull(after.getGoogleEmail());
        assertThrows(ApiException.class, () -> gmail.sync(u.getId()));                       // no Gmail request is possible any more
        assertNotNull(wf.createApplication(u.getId(), app("Manual Co", "Dev")).getId());     // manual tracking unaffected
    }

    @Test void refreshTokensAreStoredEncrypted() {
        User u = user();
        GmailIntegration g = new GmailIntegration(); g.setUserId(u.getId()); g.setStatus(GmailStatus.CONNECTED); g.setRefreshTokenEnc(crypto.encrypt("1//plain-refresh-token"));
        integrations.save(g); em.flush(); em.clear();
        String stored = integrations.findByUserId(u.getId()).orElseThrow().getRefreshTokenEnc();
        assertFalse(stored.contains("plain-refresh-token"));
        assertEquals("1//plain-refresh-token", crypto.decrypt(stored));
    }
}
