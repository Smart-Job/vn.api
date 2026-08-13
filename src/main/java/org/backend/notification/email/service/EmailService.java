package org.backend.notification.email.service;

import org.backend.notification.email.enums.EmailTemplateCode;

import java.util.Map;

public interface EmailService {

    void sendTemplateEmail(String to, EmailTemplateCode templateCode, Map<String, String> variables);
}
