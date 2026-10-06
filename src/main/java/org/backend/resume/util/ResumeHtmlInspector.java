package org.backend.resume.util;

import org.jsoup.Jsoup;
import java.util.LinkedHashSet;
import java.util.Set;

public final class ResumeHtmlInspector {
    private ResumeHtmlInspector() {}

    public static Set<String> sectionCodes(String html) {
        Set<String> codes = new LinkedHashSet<>();
        if (html == null || html.isBlank()) return codes;
        for (var element : Jsoup.parseBodyFragment(html).select("[data-section-code]")) {
            String code = element.attr("data-section-code");
            codes.add(code);
        }
        return codes;
    }
}
