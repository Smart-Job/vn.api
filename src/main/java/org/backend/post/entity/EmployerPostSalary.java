package org.backend.post.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.backend.common.entity.SoftDeleteEntity;
import org.backend.post.enums.EmployerSalaryTarget;
import org.backend.post.enums.SalaryMode;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "employer_post_salaries")
public class EmployerPostSalary extends SoftDeleteEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "min_amount")
    private Integer min;

    @Column(name = "max_amount")
    private Integer max;

    private Integer amount;

    @Column(length = 10)
    private String currency;

    @Column(length = 30)
    private String period;

    @Enumerated(EnumType.STRING)
    @Column(name = "salary_mode", nullable = false, length = 30)
    private SalaryMode salaryMode;

    @Enumerated(EnumType.STRING)
    @Column(name = "salary_target", nullable = false, length = 30)
    private EmployerSalaryTarget salaryTarget = EmployerSalaryTarget.PERSON;
}
