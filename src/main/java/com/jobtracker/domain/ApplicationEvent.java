package com.jobtracker.domain;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "application_events")
@Getter @Setter @NoArgsConstructor
public class ApplicationEvent {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name="user_id", nullable=false)
    private Long userId;

    @Column(name="application_id", nullable=false)
    private Long applicationId;

    @Column(name="event_type", length=40, nullable=false)
    private String eventType;

    @Column(name="title", length=200, nullable=false)
    private String title;

    @Column(name="description", length=1000, nullable=true)
    private String description;

    @Column(name="detection_id", nullable=true)
    private Long detectionId;

    @Column(name="occurred_at", nullable=false)
    private Instant occurredAt = Instant.now();

    @Column(name="created_at", nullable=false)
    private Instant createdAt = Instant.now();
}
