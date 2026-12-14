package com.jobtracker.domain;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "gmail_sync_runs")
@Getter @Setter @NoArgsConstructor
public class GmailSyncRun {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name="user_id", nullable=false)
    private Long userId;

    @Column(name="started_at", nullable=false)
    private Instant startedAt = Instant.now();

    @Column(name="finished_at", nullable=true)
    private Instant finishedAt;

    @Column(name="status", length=20, nullable=true)
    private String status;

    @Column(name="fetched", nullable=false)
    private Integer fetched = 0;

    @Column(name="new_detections", nullable=false)
    private Integer newDetections = 0;

    @Column(name="message", length=500, nullable=true)
    private String message;
}
