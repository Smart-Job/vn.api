package org.backend.common.i18n;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.config.PropertiesFactoryBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.io.ClassPathResource;

import java.text.MessageFormat;
import java.util.Locale;
import java.util.Map;

@Configuration
public class ErrorMessageLanguage {

    private static ErrorMessageLanguage instance;

    @Resource(name = "vietnameseMessages")
    private Map<String, String> vietnameseMessages;

    @Resource(name = "englishMessages")
    private Map<String, String> englishMessages;

    @PostConstruct
    void init() {
        instance = this;
    }

    @Bean(name = "vietnameseMessages")
    public static PropertiesFactoryBean vietnameseMessagesMapper() {
        PropertiesFactoryBean bean = new PropertiesFactoryBean();
        bean.setLocation(new ClassPathResource("i18n/messages-vi.properties"));
        bean.setFileEncoding("UTF-8");
        return bean;
    }

    @Bean(name = "englishMessages")
    public static PropertiesFactoryBean englishMessagesMapper() {
        PropertiesFactoryBean bean = new PropertiesFactoryBean();
        bean.setLocation(new ClassPathResource("i18n/messages-en.properties"));
        bean.setFileEncoding("UTF-8");
        return bean;
    }

    public static String resolve(String key, Object... args) {
        if (instance == null) {
            return key;
        }
        return instance.get(key, args);
    }

    public String get(String key, Object... args) {
        return get(key, LocaleContextHolder.getLocale().getLanguage(), args);
    }

    public String get(String key, String language, Object... args) {
        String template = "en".equalsIgnoreCase(language)
                ? englishMessages.get(key)
                : vietnameseMessages.get(key);

        if (template == null) {
            template = englishMessages.get(key);
        }
        if (template == null) {
            return key;
        }

        return MessageFormat.format(template, args);
    }

    public String get(String key, Locale locale, Object... args) {
        String language = locale == null ? "vi" : locale.getLanguage();
        return get(key, language, args);
    }
}
