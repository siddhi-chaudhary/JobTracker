package com.jobtracker.domain;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "imported_emails")
@Getter @Setter @NoArgsConstructor
public class ImportedEmail {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name="user_id", nullable=false)
    private Long userId;

    @Column(name="gmail_message_id", length=64, nullable=false)
    private String gmailMessageId;

    @Column(name="thread_id", length=64, nullable=true)
    private String threadId;

    @Column(name="subject", length=500, nullable=true)
    private String subject;

    @Column(name="sender", length=320, nullable=true)
    private String sender;

    @Column(name="received_at", nullable=true)
    private Instant receivedAt;

    @Column(name="excerpt", columnDefinition="TEXT")
    private String excerpt;

    @Column(name="created_at", nullable=false)
    private Instant createdAt = Instant.now();
}
