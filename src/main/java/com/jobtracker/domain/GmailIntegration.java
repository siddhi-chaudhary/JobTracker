package com.jobtracker.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "gmail_integrations")
@Getter @Setter @NoArgsConstructor
public class GmailIntegration {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name="user_id", nullable=false)
    private Long userId;

    @Column(name="google_email", length=320, nullable=true)
    private String googleEmail;

    @JsonIgnore @Column(name="refresh_token_enc", length=1000, nullable=true)
    private String refreshTokenEnc;

    @Enumerated(EnumType.STRING) @Column(name="status", length=40, nullable=false)
    private GmailStatus status = GmailStatus.DISCONNECTED;

    @Column(name="scope", length=500, nullable=true)
    private String scope;

    @Column(name="connected_at", nullable=true)
    private Instant connectedAt;

    @Column(name="last_sync_at", nullable=true)
    private Instant lastSyncAt;

    @Column(name="last_sync_status", length=40, nullable=true)
    private String lastSyncStatus;

    @Column(name="last_sync_message", length=500, nullable=true)
    private String lastSyncMessage;
}
