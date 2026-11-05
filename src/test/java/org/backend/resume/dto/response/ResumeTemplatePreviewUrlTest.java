package org.backend.resume.dto.response;

import org.backend.resume.entity.ResumeTemplate;
import org.backend.resume.entity.ResumeTemplateRevision;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResumeTemplatePreviewUrlTest {
    @Test
    void bundledTemplatesExposeExistingPreviewsInBothCatalogResponses() {
        for (String code : List.of("heritage-brown", "executive-navy", "atelier-sage", "modern-graphite")) {
            var template = template(code);
            var expected = "/resume-template-previews/" + code + ".png";
            assertTrue(ResumeTemplateSummaryResponse.from(template).getThumbnailUrl().endsWith(expected));
            assertTrue(ResumeTemplateResponse.from(template).getThumbnailUrl().endsWith(expected));
            assertNotNull(getClass().getResource("/static" + expected));
        }
    }

    @Test
    void legacyTemplateWithoutThumbnailHasNoBundledPreview() {
        assertNull(ResumeTemplateSummaryResponse.from(template("basic")).getThumbnailUrl());
    }

    @Test
    void laterAdminRevisionDoesNotUseStaleBundledPreview() {
        var template = template("heritage-brown");
        template.getCurrentRevision().setRevisionNo(3);
        assertNull(ResumeTemplateSummaryResponse.from(template).getThumbnailUrl());
    }

    private ResumeTemplate template(String code) {
        var template = ResumeTemplate.builder().id(1L).code(code).name(code).active(true).build();
        template.setCurrentRevision(ResumeTemplateRevision.builder()
                .template(template).revisionNo(1).templateHtml("<div class='cv-page'></div>").build());
        return template;
    }
}
