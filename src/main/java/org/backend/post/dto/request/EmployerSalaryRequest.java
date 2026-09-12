package org.backend.post.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.backend.post.enums.EmployerSalaryTarget;
import org.backend.post.enums.SalaryMode;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class EmployerSalaryRequest {

    @Min(value = 0, message = "EMPLOYER_POST_VALID_SALARY_MIN_INVALID")
    private Integer min;

    @Min(value = 0, message = "EMPLOYER_POST_VALID_SALARY_MAX_INVALID")
    private Integer max;

    @Min(value = 0, message = "EMPLOYER_POST_VALID_SALARY_AMOUNT_INVALID")
    private Integer amount;

    @Size(max = 10, message = "EMPLOYER_POST_VALID_CURRENCY_MAX_10")
    private String currency;

    @Size(max = 30, message = "EMPLOYER_POST_VALID_SALARY_PERIOD_MAX_30")
    private String period;

    private SalaryMode salaryMode;

    private EmployerSalaryTarget salaryTarget;
}
