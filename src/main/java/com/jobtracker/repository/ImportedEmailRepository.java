package com.jobtracker.repository;

import java.time.Instant;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
import com.jobtracker.domain.*;
import org.springframework.transaction.annotation.Transactional;

public interface ImportedEmailRepository extends JpaRepository<ImportedEmail, Long> {
    boolean existsByUserIdAndGmailMessageId(Long userId, String gmailMessageId);
    Optional<ImportedEmail> findByIdAndUserId(Long id, Long userId);
    @Transactional void deleteByUserId(Long userId);
}
