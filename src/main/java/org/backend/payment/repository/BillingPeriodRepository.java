package org.backend.payment.repository;

import org.backend.payment.entity.BillingPeriod;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BillingPeriodRepository extends JpaRepository<BillingPeriod, Long> {

    Optional<BillingPeriod> findByMonthsAndActiveTrue(Integer months);

    Optional<BillingPeriod> findByMonths(Integer months);

    List<BillingPeriod> findAllByActiveTrueOrderByMonthsAsc();

    List<BillingPeriod> findAllByOrderByMonthsAsc();
}
