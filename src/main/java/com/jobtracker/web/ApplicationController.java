package com.jobtracker.web;

import com.jobtracker.domain.*;
import com.jobtracker.repository.*;
import com.jobtracker.security.CurrentUser;
import com.jobtracker.service.ApplicationWorkflowService;
import com.jobtracker.service.ApplicationWorkflowService.AppInput;
import com.jobtracker.service.Views;
import jakarta.persistence.criteria.Predicate;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/applications")
public class ApplicationController {
    private final ApplicationWorkflowService wf; private final JobApplicationRepository apps; private final ApplicationEventRepository events;
    private final InterviewRepository interviews; private final CalendarEventRepository calendar; private final EmailDetectionRepository detections;
    private final ImportedEmailRepository emails; private final Views views;

    public ApplicationController(ApplicationWorkflowService wf, JobApplicationRepository apps, ApplicationEventRepository events, InterviewRepository interviews,
                                 CalendarEventRepository calendar, EmailDetectionRepository detections, ImportedEmailRepository emails, Views views) {
        this.wf = wf; this.apps = apps; this.events = events; this.interviews = interviews; this.calendar = calendar; this.detections = detections; this.emails = emails; this.views = views;
    }

    @GetMapping
    Map<String, Object> list(@RequestParam(required = false) String q, @RequestParam(required = false) AppStatus status,
                             @RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to,
                             @RequestParam(defaultValue = "false") boolean archived,
                             @RequestParam(defaultValue = "updatedAt") String sort, @RequestParam(defaultValue = "desc") String dir,
                             @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size,
                             @RequestParam(required = false) String group) {
        Long uid = CurrentUser.id();
        Set<String> sortable = Set.of("company", "role", "applicationDate", "status", "updatedAt", "location", "jobType");
        String sortField = sortable.contains(sort) ? sort : "updatedAt";
        Specification<JobApplication> spec = (root, cq, cb) -> {
            List<Predicate> p = new ArrayList<>();
            p.add(cb.equal(root.get("userId"), uid));                                  // ownership always first
            p.add(cb.equal(root.get("archived"), archived));
            if (status != null) p.add(cb.equal(root.get("status"), status));
            if ("submitted".equals(group)) p.add(cb.notEqual(root.get("status"), AppStatus.SAVED));
            if ("pending".equals(group)) p.add(root.get("status").in(AppStatus.APPLIED, AppStatus.ASSESSMENT, AppStatus.INTERVIEW, AppStatus.AWAITING_RESPONSE));
            if ("offers".equals(group)) p.add(root.get("status").in(AppStatus.OFFER_RECEIVED, AppStatus.OFFER_ACCEPTED, AppStatus.OFFER_DECLINED));
            if (from != null) p.add(cb.greaterThanOrEqualTo(root.get("applicationDate"), from));
            if (to != null) p.add(cb.lessThanOrEqualTo(root.get("applicationDate"), to));
            if (q != null && !q.isBlank()) {
                String like = "%" + q.trim().toLowerCase().replace("%", "").replace("_", "") + "%";
                p.add(cb.or(cb.like(cb.lower(root.get("company")), like), cb.like(cb.lower(root.get("role")), like),
                            cb.like(cb.lower(cb.coalesce(root.<String>get("tags"), "")), like)));
            }
            return cb.and(p.toArray(new Predicate[0]));
        };
        Sort s = Sort.by("asc".equalsIgnoreCase(dir) ? Sort.Direction.ASC : Sort.Direction.DESC, sortField);
        Page<JobApplication> pg = apps.findAll(spec, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), s));
        return Map.of("items", pg.getContent(), "page", pg.getNumber(), "size", pg.getSize(), "total", pg.getTotalElements(), "totalPages", pg.getTotalPages());
    }

    @PostMapping JobApplication create(@RequestBody AppInput in) { return wf.createApplication(CurrentUser.id(), in); }

    @GetMapping("/{id}")
    Map<String, Object> get(@PathVariable Long id) {
        Long uid = CurrentUser.id();
        JobApplication a = wf.app(uid, id);
        List<Map<String, Object>> related = detections.findByLinkedApplicationIdAndUserId(id, uid).stream().map(d -> {
            ImportedEmail e = emails.findById(d.getImportedEmailId()).orElse(null);
            return views.of(d, "subject", e == null ? null : e.getSubject(), "sender", e == null ? null : e.getSender(), "receivedAt", e == null ? null : e.getReceivedAt());
        }).collect(Collectors.toList());
        return Map.of("application", a,
            "events", events.findByApplicationIdAndUserIdOrderByOccurredAtDesc(id, uid),
            "interviews", interviews.findByApplicationIdAndUserIdOrderByStartsAtAsc(id, uid),
            "emails", related,
            "calendarEvents", calendar.findByApplicationIdAndUserIdOrderByStartsAtAsc(id, uid));
    }

    @PutMapping("/{id}") JobApplication put(@PathVariable Long id, @RequestBody AppInput in) { return wf.updateApplication(CurrentUser.id(), id, in); }
    @PatchMapping("/{id}") JobApplication patch(@PathVariable Long id, @RequestBody AppInput in) { return wf.updateApplication(CurrentUser.id(), id, in); }
    @DeleteMapping("/{id}") Map<String, Object> delete(@PathVariable Long id) { wf.deleteApplication(CurrentUser.id(), id); return Map.of("ok", true); }

    record NoteReq(String text) {}
    @PostMapping("/{id}/notes") Map<String, Object> note(@PathVariable Long id, @RequestBody NoteReq r) { wf.addNote(CurrentUser.id(), id, r.text()); return Map.of("ok", true); }
}
