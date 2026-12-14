package com.jobtracker.web;

import com.jobtracker.domain.*;
import com.jobtracker.repository.*;
import com.jobtracker.security.CurrentUser;
import com.jobtracker.service.ApplicationWorkflowService;
import com.jobtracker.service.ApplicationWorkflowService.InterviewInput;
import com.jobtracker.service.Views;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class InterviewController {
    private final ApplicationWorkflowService wf; private final InterviewRepository interviews; private final JobApplicationRepository apps;
    private final ApplicationEventRepository events; private final Views views;
    public InterviewController(ApplicationWorkflowService wf, InterviewRepository interviews, JobApplicationRepository apps, ApplicationEventRepository events, Views views) {
        this.wf = wf; this.interviews = interviews; this.apps = apps; this.events = events; this.views = views;
    }

    @GetMapping("/interviews")
    List<Map<String, Object>> list(@RequestParam(defaultValue = "false") boolean upcoming, @RequestParam(required = false) InterviewStatus status,
                                   @RequestParam(required = false) Long applicationId) {
        Long uid = CurrentUser.id();
        Map<Long, JobApplication> byId = apps.findByUserIdAndArchivedFalse(uid).stream().collect(Collectors.toMap(JobApplication::getId, a -> a));
        Instant now = Instant.now();
        return interviews.findByUserIdOrderByStartsAtAsc(uid).stream()
            .filter(i -> byId.containsKey(i.getApplicationId()))
            .filter(i -> status == null || i.getStatus() == status)
            .filter(i -> applicationId == null || applicationId.equals(i.getApplicationId()))
            .filter(i -> !upcoming || (i.getStartsAt().isAfter(now) && i.getStatus() == InterviewStatus.SCHEDULED))
            .map(i -> views.of(i, "company", byId.get(i.getApplicationId()).getCompany(), "role", byId.get(i.getApplicationId()).getRole()))
            .collect(Collectors.toList());
    }

    @PostMapping("/applications/{id}/interviews")
    Interview create(@PathVariable Long id, @RequestBody InterviewInput in) { return wf.addInterview(CurrentUser.id(), id, in, null); }

    @GetMapping("/interviews/{id}")
    Map<String, Object> get(@PathVariable Long id) {
        Long uid = CurrentUser.id();
        Interview i = wf.interview(uid, id);
        JobApplication a = wf.app(uid, i.getApplicationId());
        return Map.of("interview", views.of(i, "company", a.getCompany(), "role", a.getRole()),
                      "timeline", events.findByApplicationIdAndUserIdOrderByOccurredAtDesc(a.getId(), uid).stream()
                          .filter(e -> e.getEventType().startsWith("INTERVIEW")).collect(Collectors.toList()));
    }
    @PatchMapping("/interviews/{id}") Interview patch(@PathVariable Long id, @RequestBody InterviewInput in) { return wf.updateInterview(CurrentUser.id(), id, in); }
    @DeleteMapping("/interviews/{id}") Map<String, Object> delete(@PathVariable Long id) { wf.deleteInterview(CurrentUser.id(), id); return Map.of("ok", true); }
}
