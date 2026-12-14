package com.jobtracker.repository;

import java.time.Instant;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
import com.jobtracker.domain.*;
import org.springframework.transaction.annotation.Transactional;

public interface ApplicationEventRepository extends JpaRepository<ApplicationEvent, Long> {
    List<ApplicationEvent> findByApplicationIdAndUserIdOrderByOccurredAtDesc(Long applicationId, Long userId);
    List<ApplicationEvent> findTop15ByUserIdOrderByOccurredAtDesc(Long userId);
    boolean existsByDetectionIdAndEventType(Long detectionId, String eventType);
}
