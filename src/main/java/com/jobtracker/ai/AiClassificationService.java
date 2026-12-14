package com.jobtracker.ai;

import com.jobtracker.config.AppProperties;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
public class AiClassificationService {
    private static final Logger log = LoggerFactory.getLogger(AiClassificationService.class);
    private final EmailClassifier primary; private final HeuristicClassifier fallback = new HeuristicClassifier();

    public AiClassificationService(AppProperties props, RestClient.Builder builder) {
        AppProperties.Ai ai = props.ai();
        boolean llm = ai != null && ai.provider() != null && !"heuristic".equalsIgnoreCase(ai.provider()) && ai.apiKey() != null && !ai.apiKey().isBlank();
        if (!llm) log.warn("No AI provider key configured: using the keyword heuristic classifier (low confidence, review required)");
        this.primary = llm ? new LlmClassifier(ai, builder) : fallback;
    }

    public String providerName() { return primary.name(); }

    /** Minimises what leaves the server: no attachments, long numbers and third-party e-mail addresses masked, body capped. */
    public Classification classify(String subject, String sender, String body, Instant receivedAt) {
        String safeBody = minimise(body, sender);
        try {
            return primary.classify(clip(subject, 300), sender, safeBody, receivedAt);
        } catch (Exception e) {
            log.warn("AI classification failed ({}); falling back to heuristic", e.getClass().getSimpleName());
            return fallback.classify(subject, sender, safeBody, receivedAt);
        }
    }

    static String minimise(String body, String sender) {
        if (body == null) return "";
        String b = body.replaceAll("\\d{9,}", "[number]").replaceAll("[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+", "[email]");
        return clip(b, 3500);
    }
    private static String clip(String s, int n) { return s == null ? "" : s.length() > n ? s.substring(0, n) : s; }
}
