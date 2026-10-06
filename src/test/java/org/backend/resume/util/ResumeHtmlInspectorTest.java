package org.backend.resume.util;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ResumeHtmlInspectorTest {
    @Test
    void readsSectionCodesFromCustomHtml() {
        String html = """
                <div class="cv-page" data-cv-format="1">
                  <style>@import url('https://example.com/cv.css');</style>
                  <section data-section-code="PERSONAL"><span data-field="profile.fullName" onclick="showName()">A</span></section>
                  <section data-section-code="SKILL"><div data-repeat="skills"></div></section>
                  <script>showName()</script>
                </div>
                """;

        assertEquals(Set.of("PERSONAL", "SKILL"), ResumeHtmlInspector.sectionCodes(html));
    }

    @Test
    void extractsMarkersWithoutRequiringCvStructureOrPersonalSection() {
        assertEquals(Set.of("SKILL"), ResumeHtmlInspector.sectionCodes("""
                <main><section data-section-code="SKILL"></section>
                <section data-section-code="SKILL"></section></main>
                """));
        assertEquals(Set.of(), ResumeHtmlInspector.sectionCodes("<main>CV tùy chỉnh</main>"));
    }

    @Test
    void acceptsBlankHtmlWhenOnlyExtractingResponseMetadata() {
        assertEquals(Set.of(), ResumeHtmlInspector.sectionCodes(null));
        assertEquals(Set.of(), ResumeHtmlInspector.sectionCodes("  "));
    }
}
