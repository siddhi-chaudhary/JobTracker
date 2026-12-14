package com.jobtracker.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "calendar_events")
@Getter @Setter @NoArgsConstructor
public class CalendarEvent {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name="user_id", nullable=false)
    private Long userId;

    @Column(name="type", length=20, nullable=false)
    private String type;

    @Column(name="title", length=255, nullable=false)
    private String title;

    @Column(name="description", length=1000, nullable=true)
    private String description;

    @Column(name="starts_at", nullable=false)
    private Instant startsAt;

    @Column(name="ends_at", nullable=true)
    private Instant endsAt;

    @Column(name="all_day", nullable=false)
    private boolean allDay = false;

    @Column(name="event_date", nullable=true)
    private LocalDate eventDate;

    @Column(name="timezone", length=64, nullable=true)
    private String timezone;

    @Column(name="application_id", nullable=true)
    private Long applicationId;

    @Column(name="interview_id", nullable=true)
    private Long interviewId;

    @Column(name="status", length=20, nullable=false)
    private String status = "ACTIVE";

    @Column(name="created_at", nullable=false)
    private Instant createdAt = Instant.now();

    @Column(name="updated_at", nullable=false)
    private Instant updatedAt = Instant.now();

    @PrePersist @PreUpdate
    void touch() { this.updatedAt = Instant.now(); }
}
