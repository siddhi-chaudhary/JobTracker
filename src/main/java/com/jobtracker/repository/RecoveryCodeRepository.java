package com.jobtracker.repository;

import java.time.Instant;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
import com.jobtracker.domain.*;
import org.springframework.transaction.annotation.Transactional;

public interface RecoveryCodeRepository extends JpaRepository<RecoveryCode, Long> {
    List<RecoveryCode> findByUserIdAndUsedFalse(Long userId);
    long countByUserIdAndUsedFalse(Long userId);
    @Transactional void deleteByUserId(Long userId);
}
