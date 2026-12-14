package com.jobtracker.repository;

import java.time.Instant;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
import com.jobtracker.domain.*;
import org.springframework.transaction.annotation.Transactional;

public interface GmailSyncRunRepository extends JpaRepository<GmailSyncRun, Long> {
    List<GmailSyncRun> findTop10ByUserIdOrderByIdDesc(Long userId);
}
