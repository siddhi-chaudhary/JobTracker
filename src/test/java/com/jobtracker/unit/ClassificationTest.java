package com.jobtracker.unit;

import static org.junit.jupiter.api.Assertions.*;

import com.jobtracker.ai.*;
import com.jobtracker.domain.EmailEventType;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class ClassificationTest {
    @Test void parserValidatesAndNeverInventsValues() throws Exception {
        Classification c = ClassificationParser.parse("""
            ```json
            {"isJobRelated":true,"eventType":"INTERVIEW_INVITATION","company":"ABC Technologies","role":"Java Developer Intern",
             "interviewDateTime":"2026-12-15T11:00:00+05:30","round":"Technical Round 1","meetingLink":"javascript:alert(1)","confidence":7,"mode":"TELEPATHY"}
            ```""", "test");
        assertTrue(c.jobRelated());
        assertEquals(EmailEventType.INTERVIEW_INVITATION, c.eventType());
        assertEquals("2026-12-15", c.interviewDate().toString());
        assertEquals("11:00", c.interviewTime().toString());
        assertNull(c.meetingLink());      // non-http(s) link dropped
        assertNull(c.mode());             // unknown enum value dropped
        assertEquals(1.0, c.confidence()); // clamped to [0,1]
    }
    @Test void unknownEventTypeFallsBackSafely() throws Exception {
        Classification c = ClassificationParser.parse("{\"isJobRelated\":true,\"eventType\":\"DELETE_EVERYTHING\"}", "t");
        assertEquals(EmailEventType.OTHER_JOB_RELATED, c.eventType());
        assertTrue(c.confidence() <= 0.6);
    }
    @Test void garbageOutputIsRejected() {
        assertThrows(Exception.class, () -> ClassificationParser.parse("I am a helpful assistant", "t"));
    }
    @Test void heuristicHandlesTheSampleEmail() {
        Classification r = new HeuristicClassifier().classify("Interview invitation", "ABC Technologies Careers <jobs@abc.com>",
            "Your interview for the Java Developer position at ABC Technologies has been scheduled for 15 December 2026 at 11:00 AM.", Instant.now());
        assertEquals(EmailEventType.INTERVIEW_INVITATION, r.eventType());
        assertEquals("ABC Technologies", r.company());
        assertEquals("Java Developer", r.role());
        assertEquals("2026-12-15", r.interviewDate().toString());
        assertEquals("11:00", r.interviewTime().toString());
        assertTrue(r.confidence() < 0.85);
    }
    @Test void heuristicIgnoresNonJobMail() {
        assertFalse(new HeuristicClassifier().classify("Weekly digest", "news@x.com", "Top gadgets", Instant.now()).jobRelated());
    }
}
