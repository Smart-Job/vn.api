package org.backend.post.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.post.entity.EmployerPostSalary;
import org.backend.post.enums.EmployerSalaryTarget;
import org.backend.post.enums.SalaryMode;

@Getter
@Builder
public class EmployerSalaryResponse implements java.io.Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;
    private Integer min;
    private Integer max;
    private Integer amount;
    private String currency;
    private String period;
    private SalaryMode salaryMode;
    private EmployerSalaryTarget salaryTarget;

    public static EmployerSalaryResponse from(EmployerPostSalary salary) {
        if (salary == null) {
            return null;
        }

        return EmployerSalaryResponse.builder()
                .id(salary.getId())
                .min(salary.getMin())
                .max(salary.getMax())
                .amount(salary.getAmount())
                .currency(salary.getCurrency())
                .period(salary.getPeriod())
                .salaryMode(salary.getSalaryMode())
                .salaryTarget(salary.getSalaryTarget())
                .build();
    }
}
