package org.backend.lookup.service;

import org.backend.lookup.constant.LookupTypes;
import org.backend.lookup.entity.LookupValue;
import org.backend.lookup.repository.LookupValueRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;

import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JobCategoryCatalogTest {

    private final LookupValueRepository repository = mock(LookupValueRepository.class);
    private final JobCategoryCatalog catalog = new JobCategoryCatalog(repository);

    @AfterEach
    void resetLocale() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void groupsJobPositionsByCategoryInDisplayOrder() {
        when(repository.findByTypeAndActiveTrueOrderByDisplayOrderAscNameAsc(LookupTypes.POST_JOB_POSITION))
                .thenReturn(List.of(
                        position("JAVA_DEVELOPER", "Công nghệ thông tin", "Information Technology"),
                        position("QA_ENGINEER", "Công nghệ thông tin", "Information Technology"),
                        position("SALES_STAFF", "Kinh doanh / Bán hàng", "Sales / Business Development"),
                        position("UNGROUPED", null, null)));
        LocaleContextHolder.setLocale(Locale.forLanguageTag("vi"));

        var categories = catalog.categories();

        assertThat(categories).extracting(JobCategoryCatalog.JobCategory::code)
                .containsExactly("INFORMATION_TECHNOLOGY", "SALES_BUSINESS_DEVELOPMENT");
        assertThat(categories.get(0).name()).isEqualTo("Công nghệ thông tin");
        assertThat(categories.get(0).jobPositionCodes()).containsExactly("JAVA_DEVELOPER", "QA_ENGINEER");
        assertThat(catalog.jobPositionCodes(" information_technology ")).hasSize(2);
        assertThat(catalog.jobPositionCodes("UNKNOWN")).isEmpty();
    }

    @Test
    void slugStripsVietnameseMarks() {
        assertThat(JobCategoryCatalog.slug("Y tế / Dược")).isEqualTo("Y_TE_DUOC");
        assertThat(JobCategoryCatalog.slug("Hospitality / F&B / Tourism")).isEqualTo("HOSPITALITY_F_B_TOURISM");
        assertThat(JobCategoryCatalog.slug(" / ")).isNull();
    }

    private static LookupValue position(String code, String description, String descriptionEn) {
        return LookupValue.builder().type(LookupTypes.POST_JOB_POSITION).code(code).name(code)
                .description(description).descriptionEn(descriptionEn).displayOrder(1).build();
    }
}
