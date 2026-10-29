package org.backend.payment.repository;

import org.backend.payment.entity.SubscriptionPlan;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SubscriptionPlanRepository extends JpaRepository<SubscriptionPlan, Long> {

    Optional<SubscriptionPlan> findByCode(String code);

    Optional<SubscriptionPlan> findFirstByFreeTrue();

    List<SubscriptionPlan> findAllByActiveTrueOrderBySortOrderAscIdAsc();

    List<SubscriptionPlan> findAllByOrderBySortOrderAscIdAsc();
}
