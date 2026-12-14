package com.jobtracker.web;

import com.jobtracker.security.CurrentUser;
import com.jobtracker.service.GmailService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/integrations/google")
public class GmailController {
    private final GmailService gmail;
    public GmailController(GmailService gmail) { this.gmail = gmail; }

    @GetMapping("/connect") Map<String, Object> connect(HttpServletRequest req) { return Map.of("url", gmail.authUrl(req.getSession(true))); }

    @GetMapping("/callback")
    void callback(@RequestParam(required = false) String code, @RequestParam(required = false) String state,
                  @RequestParam(required = false) String error, HttpServletRequest req, HttpServletResponse res) throws IOException {
        String result = "connected";
        if (error != null || code == null) result = "denied";
        else try { gmail.handleCallback(CurrentUser.id(), code, state, req.getSession()); } catch (Exception e) { result = "error"; }
        res.sendRedirect("/settings.html?section=integrations&gmail=" + result);
    }

    @GetMapping("/status") Map<String, Object> status() { return gmail.status(CurrentUser.id()); }
    @PostMapping("/sync") Object sync() { return gmail.sync(CurrentUser.id()); }
    @DeleteMapping Map<String, Object> disconnect() { return gmail.disconnect(CurrentUser.id()); }
    @DeleteMapping("/imported-data") Map<String, Object> deleteData() { gmail.deleteImportedData(CurrentUser.id()); return Map.of("ok", true); }
}
