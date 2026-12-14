package com.jobtracker.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "recovery_codes")
@Getter @Setter @NoArgsConstructor
public class RecoveryCode {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name="user_id", nullable=false)
    private Long userId;

    @JsonIgnore @Column(name="code_hash", length=100, nullable=false)
    private String codeHash;

    @Column(name="used", nullable=false)
    private boolean used = false;

    @Column(name="created_at", nullable=false)
    private Instant createdAt = Instant.now();
}
