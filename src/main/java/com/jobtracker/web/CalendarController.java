package com.jobtracker.web;

import com.jobtracker.common.ApiException;
import com.jobtracker.domain.*;
import com.jobtracker.repository.*;
import com.jobtracker.security.CurrentUser;
import com.jobtracker.service.ApplicationWorkflowService;
import com.jobtracker.service.Views;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/calendar/events")
public class CalendarController {
    private final CalendarEventRepository calendar; private final JobApplicationRepository apps; private final ApplicationWorkflowService wf; private final Views views;
    public CalendarController(CalendarEventRepository calendar, JobApplicationRepository apps, ApplicationWorkflowService wf, Views views) {
        this.calendar = calendar; this.apps = apps; this.wf = wf; this.views = views;
    }
    record ReminderReq(String title, String description, Instant startsAt, Boolean allDay, LocalDate eventDate, Long applicationId) {}

    @GetMapping
    List<Map<String, Object>> list(@RequestParam(required = false) Instant from, @RequestParam(required = false) Instant to) {
        Long uid = CurrentUser.id();
        Instant f = from != null ? from : Instant.now().minus(Duration.ofDays(45)), t = to != null ? to : Instant.now().plus(Duration.ofDays(365));
        Map<Long, JobApplication> byId = apps.findByUserIdAndArchivedFalse(uid).stream().collect(Collectors.toMap(JobApplication::getId, a -> a));
        return calendar.findByUserIdAndStatusAndStartsAtBetweenOrderByStartsAtAsc(uid, "ACTIVE", f, t).stream()
            .filter(e -> e.getApplicationId() == null || byId.containsKey(e.getApplicationId()))
            .map(e -> views.of(e, "company", e.getApplicationId() == null ? null : byId.get(e.getApplicationId()).getCompany()))
            .collect(Collectors.toList());
    }

    @PostMapping
    CalendarEvent create(@RequestBody ReminderReq r) {
        Long uid = CurrentUser.id();
        if (r.title() == null || r.title().isBlank()) throw ApiException.bad("Title is required");
        CalendarEvent e = new CalendarEvent(); e.setUserId(uid); e.setType("REMINDER");
        fill(e, r, uid);
        return calendar.save(e);
    }

    @PatchMapping("/{id}")
    CalendarEvent patch(@PathVariable Long id, @RequestBody ReminderReq r) {
        Long uid = CurrentUser.id();
        CalendarEvent e = calendar.findByIdAndUserId(id, uid).orElseThrow(() -> ApiException.notFound("Event"));
        if (!"REMINDER".equals(e.getType())) throw ApiException.bad("This entry is managed by its application or interview. Edit that record instead.");
        fill(e, r, uid);
        return calendar.save(e);
    }

    @DeleteMapping("/{id}")
    Map<String, Object> delete(@PathVariable Long id) {
        CalendarEvent e = calendar.findByIdAndUserId(id, CurrentUser.id()).orElseThrow(() -> ApiException.notFound("Event"));
        if (!"REMINDER".equals(e.getType())) throw ApiException.bad("This entry is managed by its application or interview. Edit that record instead.");
        calendar.delete(e);
        return Map.of("ok", true);
    }

    private void fill(CalendarEvent e, ReminderReq r, Long uid) {
        ZoneId z = wf.zone(uid);
        if (r.title() != null) e.setTitle(r.title().trim().length() > 255 ? r.title().trim().substring(0, 255) : r.title().trim());
        if (r.description() != null) e.setDescription(r.description().length() > 1000 ? r.description().substring(0, 1000) : r.description());
        if (r.applicationId() != null) { wf.app(uid, r.applicationId()); e.setApplicationId(r.applicationId()); }   // ownership check
        boolean allDay = r.allDay() != null ? r.allDay() : e.isAllDay();
        e.setAllDay(allDay); e.setTimezone(z.getId());
        if (allDay) {
            LocalDate d = r.eventDate() != null ? r.eventDate() : (r.startsAt() != null ? r.startsAt().atZone(z).toLocalDate() : e.getEventDate());
            if (d == null) throw ApiException.bad("Date is required");
            e.setEventDate(d); e.setStartsAt(d.atStartOfDay(z).toInstant());
        } else {
            Instant s = r.startsAt() != null ? r.startsAt() : e.getStartsAt();
            if (s == null) throw ApiException.bad("Start time is required");
            e.setStartsAt(s); e.setEndsAt(s.plus(Duration.ofHours(1))); e.setEventDate(null);
        }
        e.setStatus("ACTIVE");
    }
}
