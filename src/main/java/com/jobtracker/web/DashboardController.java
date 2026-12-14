package com.jobtracker.web;

import com.jobtracker.security.CurrentUser;
import com.jobtracker.service.StatsService;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class DashboardController {
    private final StatsService stats;
    public DashboardController(StatsService stats) { this.stats = stats; }
    @GetMapping("/dashboard/summary") Map<String, Object> summary(@RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to) { return stats.dashboard(CurrentUser.id(), from, to); }
    @GetMapping("/dashboard/activity") List<Map<String, Object>> activity() { return stats.activity(CurrentUser.id()); }
    @GetMapping("/analytics") Map<String, Object> analytics(@RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to) { return stats.analytics(CurrentUser.id(), from, to); }
}
