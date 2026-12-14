package com.jobtracker.service;

import com.jobtracker.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class MailService {
    private static final Logger log = LoggerFactory.getLogger(MailService.class);
    private final JavaMailSender sender;
    private final AppProperties props;
    public MailService(JavaMailSender sender, AppProperties props) { this.sender = sender; this.props = props; }

    /** Message bodies (OTPs, reset links) are never logged. */
    public boolean send(String to, String subject, String body) {
        if (!props.mail().enabled()) { log.warn("Mail delivery disabled (APP_MAIL_ENABLED=false); message to a user was NOT sent"); return false; }
        try {
            SimpleMailMessage m = new SimpleMailMessage();
            m.setFrom(props.mail().from()); m.setTo(to); m.setSubject(subject); m.setText(body);
            sender.send(m);
            return true;
        } catch (Exception e) { log.error("Mail delivery failed: {}", e.getClass().getSimpleName()); return false; }
    }
}
