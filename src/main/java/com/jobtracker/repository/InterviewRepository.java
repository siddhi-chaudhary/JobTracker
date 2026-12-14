package com.jobtracker.repository;

import java.time.Instant;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
import com.jobtracker.domain.*;
import org.springframework.transaction.annotation.Transactional;

public interface InterviewRepository extends JpaRepository<Interview, Long> {
    Optional<Interview> findByIdAndUserId(Long id, Long userId);
    List<Interview> findByUserIdOrderByStartsAtAsc(Long userId);
    List<Interview> findByApplicationIdAndUserIdOrderByStartsAtAsc(Long applicationId, Long userId);
    List<Interview> findByStatusAndReminderSentFalseAndStartsAtBetween(InterviewStatus status, Instant from, Instant to);
}
