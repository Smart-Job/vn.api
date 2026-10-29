package org.backend.agent.tool;

import lombok.RequiredArgsConstructor;
import org.backend.address.entity.Province;
import org.backend.address.repository.ProvinceRepository;
import org.backend.home.service.JobMatchScorer;
import org.backend.lookup.constant.LookupTypes;
import org.backend.lookup.entity.LookupValue;
import org.backend.lookup.repository.LookupValueRepository;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Đổi chữ model sinh ra ("Java", "Backend Developer", "Hà Nội") sang lookup/province thật,
 * cùng luật so khớp với trang chủ (JobMatchScorer). Tên trùng khít được ưu tiên hơn trùng một phần.
 */
@Component
@RequiredArgsConstructor
public class AgentLookupResolver {

    private final LookupValueRepository lookupValueRepository;
    private final ProvinceRepository provinceRepository;

    public Optional<LookupValue> skill(String text) {
        if (!StringUtils.hasText(text)) {
            return Optional.empty();
        }
        List<LookupValue> skills = active(LookupTypes.POST_SKILL);
        return exact(skills, text)
                .or(() -> skills.stream().filter(skill -> JobMatchScorer.matchesSkill(text, variants(skill))).findFirst());
    }

    public Optional<LookupValue> jobPosition(String text) {
        if (!StringUtils.hasText(text)) {
            return Optional.empty();
        }
        List<LookupValue> positions = active(LookupTypes.POST_JOB_POSITION);
        return exact(positions, text).or(() -> positions.stream()
                .filter(position -> JobMatchScorer.matchesPosition(List.of(text), variants(position))).findFirst());
    }

    public Optional<LookupValue> benefit(String text) {
        return byName(LookupTypes.POST_BENEFIT, text);
    }

    public Optional<LookupValue> experienceLevel(String text) {
        return byName(LookupTypes.POST_EXPERIENCE_LEVEL, text);
    }

    public Optional<Province> province(String text) {
        if (!StringUtils.hasText(text)) {
            return Optional.empty();
        }
        return provinceRepository.findAllByOrderByNameAsc().stream()
                .filter(province -> JobMatchScorer.matchesProvince(text, province.getName())
                        || JobMatchScorer.matchesProvince(text, province.getNameEn()))
                .findFirst();
    }

    // Phúc lợi/cấp bậc không có luật riêng ở trang chủ: trùng khít trước, rồi so theo từ như kỹ năng.
    private Optional<LookupValue> byName(String type, String text) {
        if (!StringUtils.hasText(text)) {
            return Optional.empty();
        }
        List<LookupValue> values = active(type);
        return exact(values, text)
                .or(() -> values.stream().filter(value -> JobMatchScorer.matchesSkill(text, variants(value))).findFirst());
    }

    private List<LookupValue> active(String type) {
        return lookupValueRepository.findByTypeAndActiveTrueOrderByDisplayOrderAscNameAsc(type);
    }

    private static Optional<LookupValue> exact(List<LookupValue> values, String text) {
        String wanted = JobMatchScorer.normalize(text);
        return values.stream()
                .filter(value -> variants(value).stream().map(JobMatchScorer::normalize).anyMatch(wanted::equals))
                .findFirst();
    }

    private static List<String> variants(LookupValue value) {
        return Stream.of(value.getCode(), value.getName(), value.getNameEn()).filter(Objects::nonNull).toList();
    }
}
