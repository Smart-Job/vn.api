package org.backend.common.i18n;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.backend.user.enums.Language;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Locale;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class LanguageContextFilter extends OncePerRequestFilter {

    private static final String ACCEPT_LANGUAGE = "Accept-Language";
    public static final String REQUEST_LOCALE_ATTRIBUTE = LanguageContextFilter.class.getName() + ".locale";

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {
        Locale locale = resolveLocale(request.getHeader(ACCEPT_LANGUAGE));
        request.setAttribute(REQUEST_LOCALE_ATTRIBUTE, locale);
        LocaleContextHolder.setLocale(locale);
        try {
            filterChain.doFilter(request, response);
        } finally {
            LocaleContextHolder.resetLocaleContext();
        }
    }

    private Locale resolveLocale(String acceptLanguage) {
        if (!StringUtils.hasText(acceptLanguage)) {
            return Language.VI.toLocale();
        }

        try {
            for (Locale.LanguageRange range : Locale.LanguageRange.parse(acceptLanguage)) {
                String value = range.getRange();
                Language language = Language.fromTag(value);
                if (language == Language.EN || value.toLowerCase(Locale.ROOT).startsWith("vi")) {
                    return language.toLocale();
                }
            }
        } catch (IllegalArgumentException ignored) {
            return Language.fromTag(acceptLanguage).toLocale();
        }

        return Language.VI.toLocale();
    }
}
