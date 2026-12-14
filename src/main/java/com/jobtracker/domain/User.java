package com.jobtracker.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "users")
@Getter @Setter @NoArgsConstructor
public class User {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name="email", length=255, nullable=false)
    private String email;

    @JsonIgnore @Column(name="password_hash", length=100, nullable=false)
    private String passwordHash;

    @Column(name="full_name", length=120, nullable=false)
    private String fullName;

    @Column(name="phone", length=30, nullable=true)
    private String phone;

    @Column(name="headline", length=160, nullable=true)
    private String headline;

    @Column(name="location", length=120, nullable=true)
    private String location;

    @Enumerated(EnumType.STRING) @Column(name="status", length=40, nullable=false)
    private UserStatus status = UserStatus.PENDING;

    @JsonIgnore @Column(name="mfa_enabled", nullable=false)
    private boolean mfaEnabled = false;

    @JsonIgnore @Column(name="mfa_secret_enc", length=500, nullable=true)
    private String mfaSecretEnc;

    @Column(name="created_at", nullable=false)
    private Instant createdAt = Instant.now();

    @Column(name="last_login_at", nullable=true)
    private Instant lastLoginAt;
}
