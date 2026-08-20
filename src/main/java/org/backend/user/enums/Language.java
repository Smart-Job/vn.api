package org.backend.user.enums;

import java.util.Locale;
import java.util.Set;

public enum Language {
    VI("vi"),
    EN("en");

    private static final Language DEFAULT = VI;
    private static final Set<String> SUPPORTED = Set.of("vi", "en");

    private final String tag;

    Language(String tag) {
        this.tag = tag;
    }

    public String getTag() {
        return tag;
    }

    public Locale toLocale() {
        return Locale.forLanguageTag(tag);
    }

    public static Language fromTag(String languageTag) {
        if (languageTag == null || languageTag.isBlank()) {
            return DEFAULT;
        }

        Locale locale = Locale.forLanguageTag(languageTag.trim());
        String language = locale.getLanguage();
        if (!SUPPORTED.contains(language)) {
            return DEFAULT;
        }

        return "en".equalsIgnoreCase(language) ? EN : VI;
    }
}
