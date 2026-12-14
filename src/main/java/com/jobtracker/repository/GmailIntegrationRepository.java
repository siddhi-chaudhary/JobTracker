package com.jobtracker.repository;

import java.time.Instant;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
import com.jobtracker.domain.*;
import org.springframework.transaction.annotation.Transactional;

public interface GmailIntegrationRepository extends JpaRepository<GmailIntegration, Long> {
    Optional<GmailIntegration> findByUserId(Long userId);
    List<GmailIntegration> findByStatus(GmailStatus status);
}
