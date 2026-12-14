package com.jobtracker.domain;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "email_verification_codes")
@Getter @Setter @NoArgsConstructor
public class VerificationCode {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name="user_id", nullable=false)
    private Long userId;

    @Column(name="purpose", length=30, nullable=false)
    private String purpose;

    @Column(name="new_email", length=255, nullable=true)
    private String newEmail;

    @Column(name="code_hash", length=100, nullable=false)
    private String codeHash;

    @Column(name="expires_at", nullable=false)
    private Instant expiresAt;

    @Column(name="attempts", nullable=false)
    private Integer attempts = 0;

    @Column(name="used", nullable=false)
    private boolean used = false;

    @Column(name="last_sent_at", nullable=false)
    private Instant lastSentAt = Instant.now();

    @Column(name="created_at", nullable=false)
    private Instant createdAt = Instant.now();
}
