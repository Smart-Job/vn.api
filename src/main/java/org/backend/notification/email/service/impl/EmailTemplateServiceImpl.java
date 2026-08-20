package org.backend.notification.email.service.impl;

import lombok.RequiredArgsConstructor;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.notification.email.config.EmailProperties;
import org.backend.notification.email.dto.RenderedEmailTemplate;
import org.backend.notification.email.entity.EmailTemplate;
import org.backend.notification.email.enums.EmailTemplateCode;
import org.backend.notification.email.repository.EmailTemplateRepository;
import org.backend.notification.email.service.EmailTemplateService;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Year;
import java.util.HashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class EmailTemplateServiceImpl implements EmailTemplateService {

    private final EmailTemplateRepository emailTemplateRepository;
    private final EmailProperties emailProperties;

    @Override
    @Transactional
    public void seedEmailTemplates() {
        for (EmailTemplateCode code : EmailTemplateCode.values()) {
            EmailTemplate template = emailTemplateRepository.findByCode(code)
                    .orElseGet(EmailTemplate::new);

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
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.EMAIL_TEMPLATE_NOT_FOUND));

        Map<String, String> allVariables = new HashMap<>(getDefaultVariables());
        allVariables.putAll(variables);

        String language = LocaleContextHolder.getLocale().getLanguage();
        String subject = processTemplateVariables(template.getTitleByLanguage(language), allVariables);
        String content = processTemplateVariables(template.getContentByLanguage(language), allVariables);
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
