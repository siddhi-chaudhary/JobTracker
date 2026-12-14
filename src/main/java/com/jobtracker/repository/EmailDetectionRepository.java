package com.jobtracker.repository;

import java.time.Instant;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
import com.jobtracker.domain.*;
import org.springframework.transaction.annotation.Transactional;

public interface EmailDetectionRepository extends JpaRepository<EmailDetection, Long> {
    Optional<EmailDetection> findByIdAndUserId(Long id, Long userId);
    Optional<EmailDetection> findByImportedEmailId(Long importedEmailId);
    List<EmailDetection> findByUserIdOrderByCreatedAtDesc(Long userId);
    List<EmailDetection> findByLinkedApplicationIdAndUserId(Long applicationId, Long userId);
}
