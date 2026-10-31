package org.backend.resume.service.parse;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.backend.agent.config.LlmProperties;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ServiceUnavailableException;
import org.backend.resume.config.ResumeParseProperties;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.IOException;

/**
 * Plain text of a CV file. PDF is read here with PDFBox: core-ai file/read silently drops some lines of TopCV
 * exports (a repeated "Thành viên" heading, whole bullets). DOCX goes to core-ai, on the same host as the LLM.
 */
@Slf4j
@Component
public class CvTextReader {

    private static final String READ_ERROR_PREFIX = "Error reading";

    private final LlmProperties llmProperties;
    private final ResumeParseProperties properties;
    private final RestClient restClient;

    public CvTextReader(LlmProperties llmProperties, ResumeParseProperties properties,
                        RestClient.Builder restClientBuilder) {
        this.llmProperties = llmProperties;
        this.properties = properties;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.getFileReadTimeout());
        requestFactory.setReadTimeout(properties.getFileReadTimeout());
        RestClient.Builder builder = restClientBuilder.clone().requestFactory(requestFactory);
        if (StringUtils.hasText(llmProperties.getBaseUrl())) {
            builder.baseUrl(llmProperties.getBaseUrl());
        }
        this.restClient = builder.build();
    }

    /** Whitespace collapsed (line breaks kept) and cut to the configured length; too little text means none. */
    public String read(String extension, byte[] content) {
        String raw = "pdf".equals(extension) ? readPdf(content) : readWithCoreAi("cv." + extension, content);
        String text = raw == null ? "" : raw.replaceAll("[ \\t\\x0B\\f\\r]+", " ")
                .replaceAll(" ?\\n[ \\n]*", "\n").trim();
        // core-ai reports a broken file as a successful answer whose text is the error.
        if (text.startsWith(READ_ERROR_PREFIX) || text.length() < properties.getMinTextChars()) {
            log.info("CV file has no readable text ({} chars): {}", text.length(),
                    text.length() > 120 ? text.substring(0, 120) : text);
            throw new BadRequestException(ErrorMessage.RESUME_IMPORT_UNREADABLE);
        }
        return text.length() > properties.getMaxTextChars() ? text.substring(0, properties.getMaxTextChars()) : text;
    }

    /**
     * Content-stream order, not position order: CV builders draw one column at a time, so this keeps the
     * left and right columns of a two-column CV apart instead of interleaving their lines.
     */
    private String readPdf(byte[] content) {
        try (PDDocument document = Loader.loadPDF(content)) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setEndPage(properties.getMaxPdfPages());
            return stripper.getText(document);
        } catch (IOException exception) {
            log.info("CV PDF cannot be read: {}", exception.getMessage());
            throw new BadRequestException(ErrorMessage.RESUME_IMPORT_UNREADABLE);
        }
    }

    private String readWithCoreAi(String fileName, byte[] content) {
        if (!StringUtils.hasText(llmProperties.getBaseUrl())) {
            throw new ServiceUnavailableException(ErrorMessage.RESUME_IMPORT_UNAVAILABLE);
        }
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", new ByteArrayResource(content) {
            @Override
            public String getFilename() {
                return fileName;
            }
        });
        FileReadResponse response;
        try {
            response = restClient.post().uri(properties.getFileReadPath())
                    .contentType(MediaType.MULTIPART_FORM_DATA).body(body)
                    .retrieve().body(FileReadResponse.class);
        } catch (RestClientException exception) {
            log.warn("CV file read failed: {}", exception.getMessage());
            throw new ServiceUnavailableException(ErrorMessage.RESUME_IMPORT_UNAVAILABLE);
        }
        if (response == null || response.responseCode() == null || response.responseCode() != 0) {
            log.warn("CV file read answered {}", response == null ? "empty body"
                    : response.responseCode() + " " + response.message());
            throw new ServiceUnavailableException(ErrorMessage.RESUME_IMPORT_UNAVAILABLE);
        }
        return response.data();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    record FileReadResponse(Integer responseCode, String message, String data) {
    }
}
