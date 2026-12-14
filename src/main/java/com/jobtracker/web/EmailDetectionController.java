package com.jobtracker.web;

import com.jobtracker.common.ApiException;
import com.jobtracker.domain.*;
import com.jobtracker.repository.*;
import com.jobtracker.security.CurrentUser;
import com.jobtracker.service.EmailReviewService;
import com.jobtracker.service.EmailReviewService.ReviewInput;
import com.jobtracker.service.Views;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/email-detections")
public class EmailDetectionController {
    private final EmailReviewService review; private final EmailDetectionRepository detections; private final ImportedEmailRepository emails; private final Views views;
    public EmailDetectionController(EmailReviewService review, EmailDetectionRepository detections, ImportedEmailRepository emails, Views views) {
        this.review = review; this.detections = detections; this.emails = emails; this.views = views;
    }

    private static final Map<String, Set<EmailEventType>> CATEGORIES = Map.of(
        "confirmations", EnumSet.of(EmailEventType.APPLICATION_CONFIRMATION),
        "assessments", EnumSet.of(EmailEventType.ASSESSMENT_INVITATION),
        "interviews", EnumSet.of(EmailEventType.INTERVIEW_INVITATION, EmailEventType.INTERVIEW_RESCHEDULE, EmailEventType.INTERVIEW_CANCELLATION, EmailEventType.INTERVIEW_RESULT),
        "rejections", EnumSet.of(EmailEventType.REJECTION),
        "offers", EnumSet.of(EmailEventType.OFFER, EmailEventType.OFFER_ACCEPTANCE, EmailEventType.OFFER_DECLINE),
        "other", EnumSet.of(EmailEventType.OTHER_JOB_RELATED, EmailEventType.ADDITIONAL_INFO_REQUEST));

    @GetMapping
    Map<String, Object> list(@RequestParam(required = false) String category, @RequestParam(required = false) String status,
                             @RequestParam(required = false) String q, @RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to,
                             @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "15") int size) {
        Long uid = CurrentUser.id();
        List<EmailDetection> all = detections.findByUserIdOrderByCreatedAtDesc(uid);
        Map<Long, ImportedEmail> mails = emails.findAllById(all.stream().map(EmailDetection::getImportedEmailId).toList()).stream().collect(Collectors.toMap(ImportedEmail::getId, e -> e));
        String needle = q == null ? "" : q.trim().toLowerCase();
        List<Map<String, Object>> rows = all.stream().filter(d -> mails.containsKey(d.getImportedEmailId())).filter(d -> {
            ImportedEmail m = mails.get(d.getImportedEmailId());
            if (category != null && !category.isBlank() && CATEGORIES.containsKey(category) && !CATEGORIES.get(category).contains(d.getEventType())) return false;
            if (status != null && !status.isBlank()) {
                try { if (d.getStatus() != ReviewStatus.valueOf(status.toUpperCase())) return false; } catch (IllegalArgumentException e) { return false; }
            }
            if (!needle.isEmpty() && !(lower(m.getSubject()).contains(needle) || lower(m.getSender()).contains(needle) || lower(d.getCompany()).contains(needle) || lower(d.getRole()).contains(needle))) return false;
            LocalDate rd = m.getReceivedAt() == null ? null : m.getReceivedAt().atZone(ZoneOffset.UTC).toLocalDate();
            return (from == null || rd == null || !rd.isBefore(from)) && (to == null || rd == null || !rd.isAfter(to));
        }).map(d -> summary(d, mails.get(d.getImportedEmailId()))).collect(Collectors.toList());
        int s = Math.max(1, Math.min(size, 100)), p = Math.max(page, 0), fromIdx = Math.min(p * s, rows.size());
        return Map.of("items", rows.subList(fromIdx, Math.min(fromIdx + s, rows.size())), "page", p, "size", s, "total", rows.size(), "totalPages", (rows.size() + s - 1) / s);
    }

    @GetMapping("/{id}")
    Map<String, Object> get(@PathVariable Long id) {
        Long uid = CurrentUser.id();
        EmailDetection d = review.detection(uid, id);
        ImportedEmail m = emails.findByIdAndUserId(d.getImportedEmailId(), uid).orElseThrow(() -> ApiException.notFound("Email"));
        Map<String, Object> out = summary(d, m);
        out.put("excerpt", m.getExcerpt());
        out.put("candidates", review.candidates(uid, d));
        return out;
    }

    @PatchMapping("/{id}/review") Map<String, Object> save(@PathVariable Long id, @RequestBody ReviewInput in) { return one(review.saveCorrections(CurrentUser.id(), id, in)); }
    @PostMapping("/{id}/confirm") Map<String, Object> confirm(@PathVariable Long id, @RequestBody(required = false) ReviewInput in) { return one(review.confirm(CurrentUser.id(), id, in)); }
    @PostMapping("/{id}/reject") Map<String, Object> reject(@PathVariable Long id) { return one(review.reject(CurrentUser.id(), id)); }
    @PostMapping("/{id}/ignore") Map<String, Object> ignore(@PathVariable Long id) { return one(review.ignore(CurrentUser.id(), id)); }
    record LinkReq(Long applicationId) {}
    @PostMapping("/{id}/link") Map<String, Object> link(@PathVariable Long id, @RequestBody LinkReq r) { return one(review.link(CurrentUser.id(), id, r.applicationId())); }

    private Map<String, Object> one(EmailDetection d) { return views.of(d); }
    private Map<String, Object> summary(EmailDetection d, ImportedEmail m) {
        return new LinkedHashMap<>(views.of(d, "subject", m.getSubject(), "sender", m.getSender(), "receivedAt", m.getReceivedAt()));
    }
    private static String lower(String s) { return s == null ? "" : s.toLowerCase(); }
}
