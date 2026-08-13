package org.backend.notification.email.service.impl;

import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.backend.notification.email.config.EmailProperties;
import org.backend.notification.email.dto.RenderedEmailTemplate;
import org.backend.notification.email.enums.EmailTemplateCode;
import org.backend.notification.email.service.EmailService;
import org.backend.notification.email.service.EmailTemplateService;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailServiceImpl implements EmailService {

    private final EmailProperties emailProperties;
    private final EmailTemplateService emailTemplateService;
    private final JavaMailSender javaMailSender;

    @Override
    public void sendTemplateEmail(String to, EmailTemplateCode templateCode, Map<String, String> variables) {
        RenderedEmailTemplate template = emailTemplateService.renderTemplate(templateCode, variables);

        if (!emailProperties.isEnabled()) {
            log.info("MAIL_ENABLED=false. Email to: {}, subject: {}", to, template.subject());
            if (variables.containsKey("verificationUrl")) {
                log.info("Email verification URL: {}", variables.get("verificationUrl"));
            }
            return;
        }

        try {
            MimeMessage message = javaMailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            helper.setFrom(emailProperties.getFrom(), emailProperties.getFromName());
            helper.setTo(to);
            helper.setSubject(template.subject());
            helper.setText(template.content(), true);
            javaMailSender.send(message);
        } catch (Exception exception) {
            log.error("Cannot send email to {}: {}", to, exception.getMessage(), exception);
        }
    }
}
