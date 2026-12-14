package com.jobtracker.ai;

import java.time.Instant;

/** Provider abstraction. Implementations: OpenAI-compatible, Anthropic, heuristic. Add a new provider by implementing this. */
public interface EmailClassifier {
    String name();
    Classification classify(String subject, String sender, String body, Instant receivedAt) throws Exception;
}
