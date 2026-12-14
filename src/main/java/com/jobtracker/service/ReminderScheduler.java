package com.jobtracker.service;

import com.jobtracker.domain.*;
import com.jobtracker.repository.*;
import java.time.Duration;
import java.time.Instant;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/** Emails a reminder ~24 hours before a scheduled interview (if the user enabled it and mail delivery is configured). */
@Service
public class ReminderScheduler {
    private final InterviewRepository interviews; private final JobApplicationRepository apps; private final UserRepository users;
    private final UserPreferencesRepository prefs; private final MailService mail;
    public ReminderScheduler(InterviewRepository interviews, JobApplicationRepository apps, UserRepository users, UserPreferencesRepository prefs, MailService mail) {
        this.interviews = interviews; this.apps = apps; this.users = users; this.prefs = prefs; this.mail = mail;
    }

    @Scheduled(fixedDelay = 3_600_000, initialDelay = 120_000)
    public void sendDueReminders() {
        Instant now = Instant.now();
        for (Interview i : interviews.findByStatusAndReminderSentFalseAndStartsAtBetween(InterviewStatus.SCHEDULED, now, now.plus(Duration.ofHours(24)))) {
            i.setReminderSent(true); interviews.save(i);               // mark first: never send twice
            if (!prefs.findByUserId(i.getUserId()).map(UserPreferences::isNotifyInterviewReminders).orElse(false)) continue;
            User u = users.findById(i.getUserId()).orElse(null);
            JobApplication a = apps.findByIdAndUserId(i.getApplicationId(), i.getUserId()).orElse(null);
            if (u == null || a == null) continue;
            mail.send(u.getEmail(), "Interview reminder: " + a.getCompany(),
                "Reminder: " + i.getRoundName() + " for " + a.getRole() + " at " + a.getCompany() + " on " + i.getInterviewDate() + " at " + i.getInterviewTime()
                + " (" + i.getTimezone() + ")." + (i.getMeetingLink() == null ? "" : "\nMeeting link: " + i.getMeetingLink()));
        }
    }
}
