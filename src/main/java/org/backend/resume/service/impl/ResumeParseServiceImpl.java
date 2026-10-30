package org.backend.resume.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.backend.agent.config.LlmProperties;
import org.backend.agent.llm.LlmClient;
import org.backend.agent.llm.LlmException;
import org.backend.agent.llm.dto.GenerateContentRequest;
import org.backend.agent.llm.dto.LlmContent;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ServiceUnavailableException;
import org.backend.file.util.FileUtil;
import org.backend.resume.config.ResumeParseProperties;
import org.backend.resume.dto.response.ResumeDraftResponse;
import org.backend.resume.service.ResumeParseService;
import org.backend.resume.service.parse.CvTextReader;
import org.backend.resume.service.parse.ResumeDraftMapper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ResumeParseServiceImpl implements ResumeParseService {

    private static final byte[] PDF_MAGIC = {'%', 'P', 'D', 'F'};
    private static final byte[] ZIP_MAGIC = {'P', 'K', 3, 4};
    /** PDF readers accept the header anywhere in the first 1024 bytes; TopCV exports start with a newline. */
    private static final int PDF_HEADER_WINDOW = 1024;

    private final ResumeParseProperties properties;
    private final LlmProperties llmProperties;
    private final LlmClient llmClient;
    private final CvTextReader textReader;
    private final ObjectMapper objectMapper;

    @Override
    public ResumeDraftResponse parse(MultipartFile file) {
        if (!properties.isEnabled() || !llmProperties.isConfigured()) {
            throw new ServiceUnavailableException(ErrorMessage.RESUME_PARSE_UNAVAILABLE);
        }
        String extension = FileUtil.extensionOf(file == null ? null : file.getOriginalFilename());
        byte[] content = content(file, extension);
        long startedAt = System.currentTimeMillis();
        String text = textReader.read(extension, content);
        String answer;
        try {
            answer = llmClient.generate(request(text)).firstCandidate().content().text();
        } catch (LlmException exception) {
            log.warn("CV parse: LLM failed: {}", exception.getMessage());
            throw new ServiceUnavailableException(ErrorMessage.RESUME_PARSE_UNAVAILABLE);
        }
        ResumeDraftResponse draft = ResumeDraftMapper.map(json(answer), LocalDate.now());
        log.info("CV parse: {} chars of text read in {}ms", text.length(), System.currentTimeMillis() - startedAt);
        return draft;
    }

    /** The extension alone is not trusted: a renamed image would come back as garbage text. */
    private byte[] content(MultipartFile file, String extension) {
        if (file == null || file.isEmpty()) throw new BadRequestException(ErrorMessage.FILE_REQUIRED);
        if (file.getSize() > properties.getMaxFileSize()) throw new BadRequestException(ErrorMessage.FILE_SIZE_EXCEEDED);
        if (!properties.getAllowedExtensions().contains(extension)) {
            throw new BadRequestException(ErrorMessage.FILE_TYPE_INVALID);
        }
        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException exception) {
            throw new BadRequestException(ErrorMessage.FILE_REQUIRED);
        }
        boolean signed = "pdf".equals(extension)
                ? startsWithin(content, PDF_MAGIC, PDF_HEADER_WINDOW) : startsWithin(content, ZIP_MAGIC, 1);
        if (!signed) throw new BadRequestException(ErrorMessage.FILE_TYPE_INVALID);
        return content;
    }

    /** Whether the signature starts in the first {@code window} bytes. */
    private static boolean startsWithin(byte[] content, byte[] signature, int window) {
        int last = Math.min(window, content.length - signature.length + 1);
        for (int offset = 0; offset < last; offset++) {
            if (Arrays.equals(content, offset, offset + signature.length, signature, 0, signature.length)) return true;
        }
        return false;
    }

    private GenerateContentRequest request(String text) {
        String level = properties.getThinkingLevel();
        return GenerateContentRequest.builder()
                .systemInstruction(LlmContent.systemText(properties.getSystemInstruction()))
                .contents(List.of(LlmContent.userText("<cv>\n" + text + "\n</cv>")))
                .generationConfig(GenerateContentRequest.GenerationConfig.builder()
                        .temperature(0.0)
                        .maxOutputTokens(properties.getMaxOutputTokens())
                        .thinkingConfig(StringUtils.hasText(level)
                                ? new GenerateContentRequest.ThinkingConfig(level, null) : null)
                        .build())
                .build();
    }

    /** The JSON object in the answer, tolerating a markdown fence or text around it. */
    private JsonNode json(String answer) {
        int start = answer == null ? -1 : answer.indexOf('{');
        int end = answer == null ? -1 : answer.lastIndexOf('}');
        if (start >= 0 && end > start) {
            try {
                JsonNode root = objectMapper.readTree(answer.substring(start, end + 1));
                if (root.isObject()) return root;
            } catch (JsonProcessingException exception) {
                log.warn("CV parse: answer is not JSON: {}", exception.getOriginalMessage());
            }
        }
        log.warn("CV parse: unusable answer ({} chars)", answer == null ? 0 : answer.length());
        throw new ServiceUnavailableException(ErrorMessage.RESUME_PARSE_UNAVAILABLE);
    }
}
