package org.backend.notification.email.service.impl;

import lombok.RequiredArgsConstructor;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.notification.email.config.EmailProperties;
import org.backend.notification.email.dto.RenderedEmailTemplate;
import org.backend.notification.email.enums.EmailTemplateCode;
import org.backend.notification.email.entity.EmailTemplate;
import org.backend.notification.email.repository.EmailTemplateRepository;
import org.backend.notification.email.service.EmailTemplateService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Year;
import java.util.HashMap;
import java.util.Map;
import java.util.StringJoiner;

@Service
@RequiredArgsConstructor
public class EmailTemplateServiceImpl implements EmailTemplateService {

    private final EmailTemplateRepository emailTemplateRepository;
    private final EmailProperties emailProperties;

    @Override
    @Transactional
    public void seedEmailTemplates() {
        for (EmailTemplateCode code : EmailTemplateCode.values()) {
            if (emailTemplateRepository.existsByCode(code)) {
                continue;
            }

            EmailTemplate template = new EmailTemplate();
            template.setCode(code);
            template.setTitle(code.getTitle());
            template.setTitleEn(code.getTitleEn());
            template.setContent(code.getContent());
            template.setContentEn(code.getContentEn());
            template.setPlaceHolders(String.join(",", code.getPlaceHolders()));
            template.setSystemTemplate(true);
            emailTemplateRepository.save(template);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public RenderedEmailTemplate renderTemplate(EmailTemplateCode code, Map<String, String> variables) {
        EmailTemplate template = emailTemplateRepository.findByCode(code)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy mẫu email"));

        Map<String, String> allVariables = new HashMap<>(getDefaultVariables());
        allVariables.putAll(variables);

        String subject = processTemplateVariables(template.getTitle(), allVariables);
        String content = processTemplateVariables(template.getContent(), allVariables);
        return new RenderedEmailTemplate(subject, content);
    }

    private String processTemplateVariables(String template, Map<String, String> variables) {
        String result = template;
        for (Map.Entry<String, String> entry : variables.entrySet()) {
            String placeholder = "{{" + entry.getKey() + "}}";
            String value = entry.getValue() == null ? "" : entry.getValue();
            result = result.replace(placeholder, value);
        }
        return result;
    }

    private Map<String, String> getDefaultVariables() {
        Map<String, String> defaults = new HashMap<>();
        defaults.put("platformName", emailProperties.getPlatformName());
        defaults.put("supportEmail", emailProperties.getSupportEmail());
        defaults.put("year", String.valueOf(Year.now().getValue()));
        return defaults;
    }
}
