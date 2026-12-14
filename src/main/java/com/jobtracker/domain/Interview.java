package com.jobtracker.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "interviews")
@Getter @Setter @NoArgsConstructor
public class Interview {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name="user_id", nullable=false)
    private Long userId;

    @Column(name="application_id", nullable=false)
    private Long applicationId;

    @Column(name="round_name", length=100, nullable=true)
    private String roundName;

    @Column(name="interview_date", nullable=false)
    private LocalDate interviewDate;

    @Column(name="interview_time", nullable=false)
    private LocalTime interviewTime;

    @Column(name="timezone", length=64, nullable=false)
    private String timezone;

    @Column(name="starts_at", nullable=false)
    private Instant startsAt;

    @Column(name="mode", length=20, nullable=true)
    private String mode;

    @Column(name="meeting_link", length=1000, nullable=true)
    private String meetingLink;

    @Column(name="location", length=255, nullable=true)
    private String location;

    @Enumerated(EnumType.STRING) @Column(name="status", length=40, nullable=false)
    private InterviewStatus status = InterviewStatus.SCHEDULED;

    @Enumerated(EnumType.STRING) @Column(name="outcome", length=40, nullable=false)
    private InterviewOutcome outcome = InterviewOutcome.AWAITING_RESULT;

    @Column(name="notes", columnDefinition="TEXT")
    private String notes;

    @Column(name="source_detection_id", nullable=true)
    private Long sourceDetectionId;

    @Column(name="reminder_sent", nullable=false)
    private boolean reminderSent = false;

    @Column(name="created_at", nullable=false)
    private Instant createdAt = Instant.now();

    @Column(name="updated_at", nullable=false)
    private Instant updatedAt = Instant.now();

    @PrePersist @PreUpdate
    void touch() { this.updatedAt = Instant.now(); }
}
