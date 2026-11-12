package org.backend.post.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
@Embeddable
public class EmployerPostSalary {

    /** Preserves legacy salary IDs; new salaries use their post ID. */
    @Column(name = "salary_id")
    private Long id;

    @Column(name = "salary_min_amount")
    private Integer min;

    @Column(name = "salary_max_amount")
    private Integer max;

    @Column(name = "salary_amount")
    private Integer amount;

    @Column(name = "salary_currency", length = 10)
    private String currency;

    @Column(name = "salary_period", length = 30)
    private String period;

    @Enumerated(EnumType.STRING)
    @Column(name = "salary_mode", length = 30)
    private SalaryMode salaryMode;

    @Enumerated(EnumType.STRING)
    @Column(name = "salary_target", length = 30)
    private EmployerSalaryTarget salaryTarget = EmployerSalaryTarget.PERSON;
}
