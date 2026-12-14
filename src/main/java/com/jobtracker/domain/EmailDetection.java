package com.jobtracker.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "email_detections")
@Getter @Setter @NoArgsConstructor
public class EmailDetection {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name="user_id", nullable=false)
    private Long userId;

    @Column(name="imported_email_id", nullable=false)
    private Long importedEmailId;

    @Column(name="job_related", nullable=false)
    private boolean jobRelated = true;

    @Enumerated(EnumType.STRING) @Column(name="event_type", length=40, nullable=false)
    private EmailEventType eventType = EmailEventType.OTHER_JOB_RELATED;

    @Column(name="company", length=200, nullable=true)
    private String company;

    @Column(name="role", length=200, nullable=true)
    private String role;

    @Column(name="application_date", nullable=true)
    private LocalDate applicationDate;

    @Column(name="interview_date", nullable=true)
    private LocalDate interviewDate;

    @Column(name="interview_time", nullable=true)
    private LocalTime interviewTime;

    @Column(name="timezone", length=64, nullable=true)
    private String timezone;

    @Column(name="round_name", length=100, nullable=true)
    private String roundName;

    @Column(name="mode", length=20, nullable=true)
    private String mode;

    @Column(name="meeting_link", length=1000, nullable=true)
    private String meetingLink;

    @Column(name="location", length=255, nullable=true)
    private String location;

    @Column(name="offer_info", columnDefinition="TEXT")
    private String offerInfo;

    @Column(name="response_deadline", nullable=true)
    private LocalDate responseDeadline;

    @Column(name="follow_up_date", nullable=true)
    private LocalDate followUpDate;

    @Enumerated(EnumType.STRING) @Column(name="interview_outcome", length=40, nullable=true)
    private InterviewOutcome interviewOutcome;

    @Column(name="confidence", nullable=false)
    private Double confidence = 0.0;

    @Column(name="classifier", length=40, nullable=true)
    private String classifier;

    @Enumerated(EnumType.STRING) @Column(name="status", length=40, nullable=false)
    private ReviewStatus status = ReviewStatus.NEEDS_REVIEW;

    @Column(name="linked_application_id", nullable=true)
    private Long linkedApplicationId;

    @Column(name="created_at", nullable=false)
    private Instant createdAt = Instant.now();

    @Column(name="reviewed_at", nullable=true)
    private Instant reviewedAt;
}
