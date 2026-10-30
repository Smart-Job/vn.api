package org.backend.resume.service.parse;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.backend.agent.config.LlmProperties;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ServiceUnavailableException;
import org.backend.resume.config.ResumeParseProperties;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CvTextReaderTest {

    // No LLM base url: anything sent to core-ai fails with 503, so a PDF that reads proves it stayed local.
    private final CvTextReader reader = new CvTextReader(new LlmProperties(), new ResumeParseProperties(),
            RestClient.builder());

    @Test
    void readsPdfLocallyKeepingEveryLineInOrder() throws IOException {
        byte[] pdf = pdf("NGUYEN VAN A", "Member", "Techmely Team 11/12/2024 - Now",
                "- Fix bugs and improve API performance.", "- Work with Git in a team of backend developers.");

        String text = reader.read("pdf", pdf);

        assertThat(text).isEqualTo("""
                NGUYEN VAN A
                Member
                Techmely Team 11/12/2024 - Now
                - Fix bugs and improve API performance.
                - Work with Git in a team of backend developers.""");
    }

    @Test
    void brokenPdfIsUnreadable() {
        assertThatThrownBy(() -> reader.read("pdf", "%PDF-1.4 broken".getBytes(StandardCharsets.US_ASCII)))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void pdfWithoutTextIsUnreadable() throws IOException {
        assertThatThrownBy(() -> reader.read("pdf", pdf("Scan")))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void docxStillGoesToCoreAi() {
        assertThatThrownBy(() -> reader.read("docx", new byte[]{'P', 'K', 3, 4}))
                .isInstanceOf(ServiceUnavailableException.class);
    }

    private static byte[] pdf(String... lines) throws IOException {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                stream.beginText();
                stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                stream.setLeading(16);
                stream.newLineAtOffset(50, 700);
                for (String line : lines) {
                    stream.showText(line);
                    stream.newLine();
                }
                stream.endText();
            }
            document.save(out);
            return out.toByteArray();
        }
    }
}
