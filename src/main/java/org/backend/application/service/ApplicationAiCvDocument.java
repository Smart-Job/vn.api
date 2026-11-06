package org.backend.application.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import org.backend.resume.dto.ResumeSectionGroupDto;
import org.backend.resume.dto.ResumeSectionItemDto;
import org.backend.resume.dto.ResumeSnapshot;
import org.jsoup.Jsoup;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** CV facts sent to the model, with stable references to every assessable CV entry. */
final class ApplicationAiCvDocument {
    private ApplicationAiCvDocument() {}

    static Document from(ResumeSnapshot snapshot, ObjectMapper mapper) {
        ObjectNode candidate = mapper.createObjectNode();
        if (snapshot.getProfile() != null) {
            candidate.put("location", plain(snapshot.getProfile().getLocationText()));
        }
        ArrayNode items = candidate.putArray("items");
        List<ItemRef> refs = new ArrayList<>();
        if (snapshot.getProfile() != null) {
            addText(items, refs, mapper, "profile:headline", "PROFILE", "Chức danh / mục tiêu",
                    snapshot.getProfile().getHeadline());
            addText(items, refs, mapper, "profile:summary", "PROFILE", "Giới thiệu bản thân",
                    snapshot.getProfile().getSummary());
        }
        addList(items, refs, mapper, "skills", "SKILL", snapshot.getSkills(),
                skill -> skill.getName());
        addList(items, refs, mapper, "experiences", "EXPERIENCE", snapshot.getExperiences(),
                row -> label(row.getPosition(), row.getCompanyName()));
        addList(items, refs, mapper, "educations", "EDUCATION", snapshot.getEducations(),
                row -> label(row.getMajor(), row.getSchoolName()));
        addList(items, refs, mapper, "projects", "PROJECT", snapshot.getProjects(),
                row -> row.getName());
        addList(items, refs, mapper, "certificates", "CERTIFICATE", snapshot.getCertificates(),
                row -> row.getName());
        addList(items, refs, mapper, "languages", "LANGUAGE", snapshot.getLanguages(),
                row -> row.getLanguageName());
        addList(items, refs, mapper, "links", "LINK", snapshot.getLinks(),
                row -> row.getLabel());
        List<ResumeSectionGroupDto> groups = snapshot.getSectionItems();
        if (groups != null) for (int groupIndex = 0; groupIndex < groups.size(); groupIndex++) {
            ResumeSectionGroupDto group = groups.get(groupIndex);
            if (group == null || group.getItems() == null) continue;
            for (int itemIndex = 0; itemIndex < group.getItems().size(); itemIndex++) {
                ResumeSectionItemDto row = group.getItems().get(itemIndex);
                if (row == null) continue;
                add(items, refs, mapper, "sectionItems:" + groupIndex + ":" + itemIndex,
                        StringUtils.hasText(group.getSectionCode()) ? group.getSectionCode() : "OTHER",
                        row.getTitle(), row);
            }
        }
        return new Document(candidate, List.copyOf(refs));
    }

    private static void addText(ArrayNode items, List<ItemRef> refs, ObjectMapper mapper, String key,
                                String section, String title, String value) {
        if (!StringUtils.hasText(value)) return;
        add(items, refs, mapper, key, section, title, mapper.createObjectNode().put("text", value));
    }

    private static <T> void addList(ArrayNode items, List<ItemRef> refs, ObjectMapper mapper,
                                    String keyPrefix, String section, List<T> rows, Function<T, String> title) {
        if (rows == null) return;
        for (int index = 0; index < rows.size(); index++) {
            T row = rows.get(index);
            if (row != null) add(items, refs, mapper, keyPrefix + ":" + index, section, title.apply(row), row);
        }
    }

    private static void add(ArrayNode items, List<ItemRef> refs, ObjectMapper mapper,
                            String key, String section, String title, Object value) {
        JsonNode content = mapper.valueToTree(value);
        sanitize(content);
        String safeTitle = StringUtils.hasText(title) ? plain(title) : section;
        ObjectNode item = items.addObject();
        item.put("key", key);
        item.put("section", section);
        item.put("title", safeTitle);
        item.set("content", content);
        refs.add(new ItemRef(key, section, safeTitle));
    }

    private static void sanitize(JsonNode node) {
        if (node instanceof ObjectNode object) {
            object.remove(List.of("id", "url", "email", "phone", "dateOfBirth", "genderText",
                    "avatarFileId", "addressDetail"));
            object.properties().forEach(entry -> {
                JsonNode child = entry.getValue();
                if (child.isTextual()) object.put(entry.getKey(), plain(child.asText()));
                else sanitize(child);
            });
        } else if (node instanceof ArrayNode array) {
            for (int i = 0; i < array.size(); i++) {
                JsonNode child = array.get(i);
                if (child.isTextual()) array.set(i, TextNode.valueOf(plain(child.asText())));
                else sanitize(child);
            }
        }
    }

    private static String label(String first, String second) {
        if (!StringUtils.hasText(first)) return second;
        return StringUtils.hasText(second) ? first + " — " + second : first;
    }

    private static String plain(String value) {
        if (!StringUtils.hasText(value)) return null;
        String text = Jsoup.parseBodyFragment(value).text().replaceAll("\\s+", " ").trim();
        return text.length() > 1500 ? text.substring(0, 1500) : text;
    }

    record Document(ObjectNode candidate, List<ItemRef> refs) {}
    record ItemRef(String key, String section, String title) {}
}
