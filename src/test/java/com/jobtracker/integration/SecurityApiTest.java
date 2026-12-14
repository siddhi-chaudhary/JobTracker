package com.jobtracker.integration;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobtracker.domain.*;
import com.jobtracker.repository.*;
import com.jobtracker.service.*;
import com.jobtracker.service.ApplicationWorkflowService.AppInput;
import com.jobtracker.service.ApplicationWorkflowService.InterviewInput;
import java.time.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "app.dev-auto-verify-email=true")
@Transactional
class SecurityApiTest {
    @Autowired MockMvc mvc; @Autowired ObjectMapper json; @Autowired UserRepository users; @Autowired UserPreferencesRepository prefs;
    @Autowired ApplicationWorkflowService wf; @Autowired TotpService totp; @Autowired ImportedEmailRepository emails; @Autowired EmailDetectionRepository detections;

    User user(String tag) {
        User u = new User(); u.setEmail(tag + System.nanoTime() + "@t.dev"); u.setPasswordHash("x"); u.setFullName(tag); u.setStatus(UserStatus.ACTIVE); u = users.save(u);
        UserPreferences p = new UserPreferences(); p.setUserId(u.getId()); prefs.save(p); return u;
    }
    RequestPostProcessor as(User u) { return authentication(new UsernamePasswordAuthenticationToken(u.getId(), null, List.of(new SimpleGrantedAuthority("ROLE_USER")))); }

    @Test void apiRequiresAuthenticationAndCsrf() throws Exception {
        mvc.perform(get("/api/applications")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/dashboard/summary")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"a@b.com\",\"password\":\"x\"}")).andExpect(status().isForbidden()); // no CSRF token
    }

    @Test void userACannotReadOrModifyUserBsData() throws Exception {
        User a = user("A"), b = user("B");
        JobApplication app = wf.createApplication(b.getId(), new AppInput("B Corp", "Dev", LocalDate.now(), null, AppStatus.APPLIED, null, null, null, null, null, null, null, null, null, null, null, null));
        Interview i = wf.addInterview(b.getId(), app.getId(), new InterviewInput("R1", LocalDate.of(2026, 12, 15), LocalTime.of(10, 0), "UTC", null, null, null, null, null, null), null);
        ImportedEmail m = new ImportedEmail(); m.setUserId(b.getId()); m.setGmailMessageId("m1"); m = emails.save(m);
        EmailDetection d = new EmailDetection(); d.setUserId(b.getId()); d.setImportedEmailId(m.getId()); d = detections.save(d);
        String body = "{\"company\":\"Hacked\"}";

        mvc.perform(get("/api/applications/" + app.getId()).with(as(a))).andExpect(status().isNotFound());
        mvc.perform(put("/api/applications/" + app.getId()).with(as(a)).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isNotFound());
        mvc.perform(patch("/api/applications/" + app.getId()).with(as(a)).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isNotFound());
        mvc.perform(delete("/api/applications/" + app.getId()).with(as(a)).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(post("/api/applications/" + app.getId() + "/interviews").with(as(a)).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"interviewDate\":\"2026-12-20\",\"interviewTime\":\"10:00\"}")).andExpect(status().isNotFound());
        mvc.perform(get("/api/interviews/" + i.getId()).with(as(a))).andExpect(status().isNotFound());
        mvc.perform(patch("/api/interviews/" + i.getId()).with(as(a)).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"notes\":\"x\"}")).andExpect(status().isNotFound());
        mvc.perform(delete("/api/interviews/" + i.getId()).with(as(a)).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(get("/api/email-detections/" + d.getId()).with(as(a))).andExpect(status().isNotFound());
        mvc.perform(post("/api/email-detections/" + d.getId() + "/confirm").with(as(a)).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isNotFound());
        mvc.perform(post("/api/email-detections/" + d.getId() + "/reject").with(as(a)).with(csrf())).andExpect(status().isNotFound());

        // lists are scoped too
        assertEquals(0, json.readTree(mvc.perform(get("/api/applications").with(as(a))).andReturn().getResponse().getContentAsString()).get("total").asInt());
        assertEquals(0, json.readTree(mvc.perform(get("/api/interviews").with(as(a))).andReturn().getResponse().getContentAsString()).size());
        assertEquals(0, json.readTree(mvc.perform(get("/api/email-detections").with(as(a))).andReturn().getResponse().getContentAsString()).get("total").asInt());
        assertEquals(0, json.readTree(mvc.perform(get("/api/dashboard/summary").with(as(a))).andReturn().getResponse().getContentAsString()).get("totalApplications").asInt());
        // owner still sees it, untouched
        mvc.perform(get("/api/applications/" + app.getId()).with(as(b))).andExpect(status().isOk());
        assertEquals("B Corp", wf.app(b.getId(), app.getId()).getCompany());
    }

    @Test void registerLoginAndMfaFlow() throws Exception {
        String email = "flow" + System.nanoTime() + "@t.dev", pw = "Passw0rd-Strong1";
        mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(java.util.Map.of("fullName", "Flow User", "email", email, "password", pw, "confirmPassword", pw)))).andExpect(status().isOk());
        mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(java.util.Map.of("email", email, "password", "wrong-password1")))).andExpect(status().isUnauthorized());
        MockHttpSession s1 = login(email, pw, false);
        mvc.perform(get("/api/me").session(s1)).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email));

        JsonNode setup = json.readTree(mvc.perform(post("/api/settings/mfa/setup").session(s1).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        String secret = setup.get("secret").asText();
        mvc.perform(post("/api/settings/mfa/enable").session(s1).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"000000\"}")).andExpect(status().isBadRequest()); // wrong code: MFA stays off
        JsonNode enabled = json.readTree(mvc.perform(post("/api/settings/mfa/enable").session(s1).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"code\":\"" + totp.codeFor(secret, System.currentTimeMillis() / 30000) + "\"}")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(10, enabled.get("recoveryCodes").size());

        MockHttpSession s2 = login(email, pw, true);                                              // password alone is no longer enough
        mvc.perform(get("/api/me").session(s2)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/mfa/verify").session(s2).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"111111\"}")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/mfa/verify").session(s2).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"" + totp.codeFor(secret, System.currentTimeMillis() / 30000) + "\"}")).andExpect(status().isOk());
        mvc.perform(get("/api/me").session(s2)).andExpect(status().isOk());

        String recovery = enabled.get("recoveryCodes").get(0).asText();                             // recovery code works exactly once
        MockHttpSession s3 = login(email, pw, true);
        mvc.perform(post("/api/auth/mfa/verify").session(s3).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"" + recovery + "\"}")).andExpect(status().isOk());
        MockHttpSession s4 = login(email, pw, true);
        mvc.perform(post("/api/auth/mfa/verify").session(s4).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"" + recovery + "\"}")).andExpect(status().isUnauthorized());
    }

    private MockHttpSession login(String email, String pw, boolean expectMfa) throws Exception {
        var res = mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(java.util.Map.of("email", email, "password", pw))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.mfaRequired").value(expectMfa)).andReturn();
        return (MockHttpSession) res.getRequest().getSession(false);
    }
}
