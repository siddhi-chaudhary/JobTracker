package com.jobtracker.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "user_preferences")
@Getter @Setter @NoArgsConstructor
public class UserPreferences {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name="user_id", nullable=false)
    private Long userId;

    @Column(name="timezone", length=64, nullable=false)
    private String timezone = "UTC";

    @Column(name="preferred_roles", length=500, nullable=true)
    private String preferredRoles;

    @Column(name="preferred_locations", length=500, nullable=true)
    private String preferredLocations;

    @Column(name="preferred_job_types", length=255, nullable=true)
    private String preferredJobTypes;

    @Column(name="experience_level", length=40, nullable=true)
    private String experienceLevel;

    @Column(name="notify_interview_reminders", nullable=false)
    private boolean notifyInterviewReminders = true;

    @Column(name="notify_email_detections", nullable=false)
    private boolean notifyEmailDetections = true;

    @Column(name="default_range_days", nullable=false)
    private Integer defaultRangeDays = 0;

    @Column(name="onboarding_completed", nullable=false)
    private boolean onboardingCompleted = false;
}
