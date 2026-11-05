package org.backend.agent.tool.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.backend.agent.dto.AgentAction;
import org.backend.agent.llm.dto.GenerateContentRequest.FunctionDeclaration;
import org.backend.agent.tool.AgentContext;
import org.backend.agent.tool.AgentTool;
import org.backend.resume.dto.ResumeProfileDto;
import org.backend.resume.dto.response.ResumeDetailResponse;
import org.backend.resume.service.ResumeService;
import org.backend.resume.service.parse.ResumeDraft;
import org.backend.resume.service.parse.ResumeDraftMapper;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Tạo CV từ thông tin người dùng mô tả trong đoạn chat, sau khi đã chọn template.
 * Tham số model sinh ra đi qua ResumeDraftMapper như CV đọc từ file: giá trị sai luật bị cắt hoặc bỏ.
 * Không có tham số template: id lấy từ request của FE, model không chọn được.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CreateResumeTool implements AgentTool {

    public static final String NAME = "create_resume";
    private static final int TITLE_MAX = 150;
    private static final String DEFAULT_TITLE = "CV từ trợ lý";
    private static final Map<String, Object> DATE = text("YYYY-MM-DD, YYYY-MM or YYYY; only the parts the user gave");

    private static final FunctionDeclaration DECLARATION = new FunctionDeclaration(NAME,
            "Create the user's CV from what they described in this conversation (and the attached CV, if any). "
                    + "Use only facts they stated; never invent employers, schools, dates, numbers or contact details. "
                    + "Omit anything unknown. Keep the user's language; do not translate.",
            Map.of("type", "object", "properties", Map.ofEntries(
                    Map.entry("title", text("Short CV name, e.g. CV Backend Developer")),
                    Map.entry("profile", object(Map.of(
                            "fullName", text("Full name"),
                            "headline", text("Job title or wanted position"),
                            "email", text("Email"),
                            "phone", text("Phone number"),
                            "dateOfBirth", text("YYYY-MM-DD"),
                            "genderText", text("Gender"),
                            "locationText", text("Province or city"),
                            "addressDetail", text("Full address"),
                            "summary", text("Career goal or introduction, tidied from the user's own words")))),
                    Map.entry("links", list(object(Map.of("label", text("e.g. GitHub"), "url", text("Full URL"))))),
                    Map.entry("experiences", list(object(Map.of(
                            "companyName", text("Company"),
                            "position", text("Position; omit if not stated"),
                            "startDate", DATE,
                            "endDate", DATE,
                            "current", Map.of("type", "boolean", "description", "Still working here"),
                            "description", text("One point per line, each starting with '- '"))))),
                    Map.entry("educations", list(object(Map.of(
                            "schoolName", text("School"),
                            "major", text("Major"),
                            "degreeName", text("Degree"),
                            "gpa", Map.of("type", "number"),
                            "gpaScale", Map.of("type", "number", "description", "4 or 10"),
                            "startDate", DATE,
                            "endDate", DATE,
                            "current", Map.of("type", "boolean", "description", "Still studying here"),
                            "description", text("One point per line, each starting with '- '"))))),
                    Map.entry("skills", list(text("One skill name, at most 4 words"))),
                    Map.entry("projects", list(object(Map.of(
                            "name", text("Project name"),
                            "role", text("Role"),
                            "url", text("Full URL"),
                            "startDate", DATE,
                            "endDate", DATE,
                            "current", Map.of("type", "boolean"),
                            "description", text("One point per line, each starting with '- '"))))),
                    Map.entry("certificates", list(object(Map.of(
                            "name", text("Certificate"),
                            "issuer", text("Issuer"),
                            "issuedDate", DATE,
                            "expiredDate", DATE,
                            "url", text("Full URL"))))),
                    Map.entry("languages", list(object(Map.of(
                            "languageName", text("Language"),
                            "proficiencyText", text("Level"),
                            "certificateName", text("e.g. IELTS"),
                            "score", text("Score"))))))));

    private final ResumeService resumeService;
    private final ObjectMapper objectMapper;

    @Override
    public FunctionDeclaration declaration() {
        return DECLARATION;
    }

    @Override
    public boolean isAvailable(AgentContext context) {
        return context.creatingResume();
    }

    @Override
    public Object execute(Map<String, Object> args, AgentContext context) {
        JsonNode root = objectMapper.valueToTree(args);
        ResumeDraft draft = ResumeDraftMapper.map(root, LocalDate.now());
        if (!hasContent(draft)) {
            return stop(context, "Not created: not enough details. Ask the user to describe the wanted position, "
                    + "experience, education and skills, then choose a template again.");
        }
        try {
            ResumeDetailResponse created = resumeService.createFromDescription(title(root, draft), draft,
                    context.templateRevisionId());
            context.action(AgentAction.resumeCreated(created.getId(), created.getTitle()));
            return stop(context, "Created the CV \"" + created.getTitle() + "\". Tell the user they can open it to "
                    + "review and edit." + (missingPosition(draft) ? " Some jobs have no position yet: ask them to "
                    + "fill it in before applying with this CV." : ""));
        } catch (RuntimeException exception) {
            log.warn("Agent could not create resume: {}", exception.getMessage());
            return stop(context, "Not created: the CV could not be saved. Ask the user to try again.");
        }
    }

    /** Chỉ có tên hay liên hệ thì chưa thành CV: tài khoản đã có sẵn các thông tin đó. */
    private static boolean hasContent(ResumeDraft draft) {
        ResumeProfileDto profile = draft.getProfile();
        return StringUtils.hasText(profile.getHeadline()) || StringUtils.hasText(profile.getSummary())
                || !isEmpty(draft.getExperiences()) || !isEmpty(draft.getEducations())
                || !isEmpty(draft.getSkills()) || !isEmpty(draft.getProjects());
    }

    private static boolean missingPosition(ResumeDraft draft) {
        return draft.getExperiences().stream().anyMatch(experience -> !StringUtils.hasText(experience.getPosition()));
    }

    private static boolean isEmpty(Collection<?> rows) {
        return rows == null || rows.isEmpty();
    }

    private static String title(JsonNode root, ResumeDraft draft) {
        String given = root.path("title").asText("").replaceAll("\\s+", " ").trim();
        String headline = draft.getProfile().getHeadline();
        String title = !given.isEmpty() ? given : StringUtils.hasText(headline) ? "CV " + headline : DEFAULT_TITLE;
        return title.length() > TITLE_MAX ? title.substring(0, TITLE_MAX).trim() : title;
    }

    private static Map<String, Object> stop(AgentContext context, String status) {
        context.resumeStatus(status);
        return Map.of("status", status);
    }

    private static Map<String, Object> text(String description) {
        return Map.of("type", "string", "description", description);
    }

    private static Map<String, Object> object(Map<String, Object> properties) {
        return Map.of("type", "object", "properties", properties);
    }

    private static Map<String, Object> list(Map<String, Object> items) {
        return Map.of("type", "array", "items", items);
    }
}
