package org.backend.resume.enums;

import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ErrorMessage;
import java.util.Optional;

public enum ResumeSectionCode {
    PERSONAL("Thông tin cá nhân", "Personal information", false, 1),
    SUMMARY("Mục tiêu nghề nghiệp", "Career objective", false, 1),
    EXPERIENCE("Kinh nghiệm làm việc", "Work experience", false, 30),
    EDUCATION("Học vấn", "Education", false, 20),
    SKILL("Kỹ năng", "Skills", false, 30),
    PROJECT("Dự án", "Projects", false, 30),
    CERTIFICATE("Chứng chỉ", "Certificates", false, 20),
    LANGUAGE("Ngoại ngữ", "Languages", false, 20),
    ACTIVITY("Hoạt động", "Activities", true, 20),
    AWARD("Danh hiệu và giải thưởng", "Honors and awards", true, 20),
    INTEREST("Sở thích", "Interests", true, 20),
    REFERENCE("Người giới thiệu", "References", true, 20),
    ADDITIONAL_INFO("Thông tin thêm", "Additional information", true, 20);

    private final String nameVi;
    private final String nameEn;
    private final boolean generic;
    private final int maxItems;

    ResumeSectionCode(String nameVi, String nameEn, boolean generic, int maxItems) {
        this.nameVi = nameVi;
        this.nameEn = nameEn;
        this.generic = generic;
        this.maxItems = maxItems;
    }

    public String getNameVi() { return nameVi; }
    public String getNameEn() { return nameEn; }
    public boolean isGeneric() { return generic; }
    public int getMaxItems() { return maxItems; }

    public static ResumeSectionCode require(String code) {
        return find(code).orElseThrow(() -> new BadRequestException(ErrorMessage.RESUME_SECTION_NOT_FOUND));
    }

    public static Optional<ResumeSectionCode> find(String code) {
        try { return Optional.of(ResumeSectionCode.valueOf(code)); }
        catch (IllegalArgumentException | NullPointerException ex) { return Optional.empty(); }
    }
}
