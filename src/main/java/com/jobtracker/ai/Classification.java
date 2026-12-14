package com.jobtracker.ai;

import com.jobtracker.domain.EmailEventType;
import com.jobtracker.domain.InterviewOutcome;
import java.time.LocalDate;
import java.time.LocalTime;

/** Validated, provider-independent result of classifying one e-mail. */
public record Classification(boolean jobRelated, EmailEventType eventType, String company, String role,
                             LocalDate applicationDate, LocalDate interviewDate, LocalTime interviewTime, String timezone,
                             String roundName, String mode, String meetingLink, String location, String offerInfo,
                             LocalDate responseDeadline, InterviewOutcome interviewOutcome, double confidence, String classifier) {}
