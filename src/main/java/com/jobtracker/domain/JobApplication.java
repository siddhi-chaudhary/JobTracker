package com.jobtracker.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "job_applications")
@Getter @Setter @NoArgsConstructor
public class JobApplication {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name="user_id", nullable=false)
    private Long userId;

    @Column(name="company", length=200, nullable=false)
    private String company;

    @Column(name="role", length=200, nullable=false)
    private String role;

    @Column(name="application_date", nullable=true)
    private LocalDate applicationDate;

    @Column(name="job_link", length=1000, nullable=true)
    private String jobLink;

    @Enumerated(EnumType.STRING) @Column(name="status", length=40, nullable=false)
    private AppStatus status = AppStatus.APPLIED;

    @Column(name="location", length=200, nullable=true)
    private String location;

    @Column(name="job_type", length=40, nullable=true)
    private String jobType;

    @Column(name="source", length=80, nullable=true)
    private String source;

    @Column(name="salary", length=60, nullable=true)
    private String salary;

    @Column(name="currency", length=10, nullable=true)
    private String currency;

    @Column(name="job_description", columnDefinition="TEXT")
    private String jobDescription;

    @Column(name="notes", columnDefinition="TEXT")
    private String notes;

    @Column(name="follow_up_date", nullable=true)
    private LocalDate followUpDate;

    @Column(name="offer_details", columnDefinition="TEXT")
    private String offerDetails;

    @Column(name="offer_deadline", nullable=true)
    private LocalDate offerDeadline;

    @Column(name="tags", length=255, nullable=true)
    private String tags;

    @Column(name="archived", nullable=false)
    private boolean archived = false;

    @Column(name="created_at", nullable=false)
    private Instant createdAt = Instant.now();

    @Column(name="updated_at", nullable=false)
    private Instant updatedAt = Instant.now();

    @PrePersist @PreUpdate
    void touch() { this.updatedAt = Instant.now(); }
}
