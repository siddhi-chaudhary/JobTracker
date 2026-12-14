package com.jobtracker.repository;

import java.time.Instant;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
import com.jobtracker.domain.*;
import org.springframework.transaction.annotation.Transactional;

public interface CalendarEventRepository extends JpaRepository<CalendarEvent, Long> {
    Optional<CalendarEvent> findByIdAndUserId(Long id, Long userId);
    Optional<CalendarEvent> findByInterviewId(Long interviewId);
    List<CalendarEvent> findByApplicationIdAndUserIdOrderByStartsAtAsc(Long applicationId, Long userId);
    Optional<CalendarEvent> findFirstByApplicationIdAndTypeAndStatus(Long applicationId, String type, String status);
    List<CalendarEvent> findByUserIdAndStatusAndStartsAtBetweenOrderByStartsAtAsc(Long userId, String status, Instant from, Instant to);
}
