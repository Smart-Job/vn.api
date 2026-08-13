package org.backend.notification.email.service;

import org.backend.notification.email.dto.RenderedEmailTemplate;
import org.backend.notification.email.enums.EmailTemplateCode;

import java.util.Map;

public interface EmailTemplateService {

    void seedEmailTemplates();

    RenderedEmailTemplate renderTemplate(EmailTemplateCode code, Map<String, String> variables);
}
