package org.backend.payment.service;

import lombok.RequiredArgsConstructor;
import org.backend.audit.AdminAuditService;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.common.response.PageResponse;
import org.backend.company.entity.Company;
import org.backend.company.repository.CompanyRepository;
import org.backend.payment.config.PaymentProperties;
import org.backend.payment.dto.request.BillingPeriodRequest;
import org.backend.payment.dto.request.SubscriptionFilterRequest;
import org.backend.payment.dto.request.SubscriptionGrantRequest;
import org.backend.payment.dto.request.SubscriptionPlanRequest;
import org.backend.payment.dto.response.BillingPeriodResponse;
import org.backend.payment.dto.response.CompanySubscriptionDetailResponse;
import org.backend.payment.dto.response.CompanySubscriptionResponse;
import org.backend.payment.dto.response.SubscriptionPlanResponse;
import org.backend.payment.entity.BillingPeriod;
import org.backend.payment.entity.CompanySubscription;
import org.backend.payment.entity.SubscriptionPlan;
import org.backend.payment.permissions.PaymentPermission;
import org.backend.payment.repository.BillingPeriodRepository;
import org.backend.payment.repository.CompanySubscriptionRepository;
import org.backend.payment.repository.SubscriptionPlanRepository;
import org.backend.role.service.AdminAccessPolicy;
import org.backend.user.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** Admin: gói, kỳ mua & giảm giá, danh sách đăng ký, tặng / gia hạn tay (vip-subscription-design.md §5). */
@Service
@RequiredArgsConstructor
public class AdminSubscriptionService {
    private final SubscriptionPlanRepository planRepository;
    private final BillingPeriodRepository periodRepository;
    private final CompanySubscriptionRepository subscriptionRepository;
    private final CompanyRepository companyRepository;
    private final SubscriptionService subscriptionService;
    private final PaymentProperties properties;
    private final AdminAccessPolicy access;
    private final AdminAuditService auditService;

    @Transactional(readOnly = true)
    public List<SubscriptionPlanResponse> plans() {
        access.requireAdmin(PaymentPermission.PAYMENT_ADMIN_READ);
        List<BillingPeriod> periods = periodRepository.findAllByActiveTrueOrderByMonthsAsc();
        return planRepository.findAllByOrderBySortOrderAscIdAsc().stream()
                .map(plan -> SubscriptionPlanResponse.forAdmin(plan, periods)).toList();
    }

    /** Mã gói cố định sau khi tạo (đăng ký / tin / đơn lưu snapshot theo mã). Gói Miễn phí luôn 0đ và luôn bật. */
    @Transactional
    public SubscriptionPlanResponse savePlan(Long id, SubscriptionPlanRequest request) {
        User actor = access.beginMutation(PaymentPermission.PAYMENT_ADMIN_CATALOG_MANAGE);
        String code = request.getCode().trim().toUpperCase();
        SubscriptionPlan plan = id == null ? SubscriptionPlan.builder().code(code).free(false).build()
                : planRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.SUBSCRIPTION_PLAN_NOT_FOUND));
        if (id != null && !plan.getCode().equals(code)) throw new BadRequestException(ErrorMessage.SUBSCRIPTION_PLAN_INVALID);
        planRepository.findByCode(code).filter(other -> !Objects.equals(other.getId(), id)).ifPresent(other -> {
            throw new BadRequestException(ErrorMessage.SUBSCRIPTION_PLAN_DUPLICATE);
        });
        boolean active = request.getActive() == null || request.getActive();
        if (plan.isFree() ? request.getMonthlyPrice() != 0 || !active
                : request.getMonthlyPrice() < properties.getMinOrderAmount()) {
            throw new BadRequestException(ErrorMessage.SUBSCRIPTION_PLAN_INVALID);
        }
        Map<String, Object> before = id == null ? Map.of() : planState(plan);
        plan.setName(request.getName().trim());
        plan.setDescription(StringUtils.hasText(request.getDescription()) ? request.getDescription().trim() : null);
        plan.setMonthlyPrice(request.getMonthlyPrice());
        plan.setPostQuota(request.getPostQuota());
        plan.setFeaturedQuota(request.getFeaturedQuota());
        plan.setFeaturedDays(request.getFeaturedDays());
        plan.setInterviewMinutes(request.getInterviewMinutes());
        plan.setPostVisibleDays(request.getPostVisibleDays());
        plan.setListingPriority(request.getListingPriority());
        plan.setBadgeLabel(StringUtils.hasText(request.getBadgeLabel()) ? request.getBadgeLabel().trim() : null);
        plan.setSortOrder(request.getSortOrder() == null ? 0 : request.getSortOrder());
        plan.setActive(active);
        plan = planRepository.saveAndFlush(plan);
        auditService.record(actor, id == null ? "SUBSCRIPTION_PLAN_CREATE" : "SUBSCRIPTION_PLAN_UPDATE",
                "SUBSCRIPTION_PLAN", plan.getId(), before, planState(plan));
        return SubscriptionPlanResponse.forAdmin(plan, periodRepository.findAllByActiveTrueOrderByMonthsAsc());
    }

    @Transactional(readOnly = true)
    public List<BillingPeriodResponse> periods() {
        access.requireAdmin(PaymentPermission.PAYMENT_ADMIN_READ);
        return periodRepository.findAllByOrderByMonthsAsc().stream().map(BillingPeriodResponse::from).toList();
    }

    @Transactional
    public BillingPeriodResponse savePeriod(Long id, BillingPeriodRequest request) {
        User actor = access.beginMutation(PaymentPermission.PAYMENT_ADMIN_CATALOG_MANAGE);
        BillingPeriod period = id == null ? new BillingPeriod()
                : periodRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.SUBSCRIPTION_PERIOD_NOT_FOUND));
        periodRepository.findByMonths(request.getMonths()).filter(other -> !Objects.equals(other.getId(), id)).ifPresent(other -> {
            throw new BadRequestException(ErrorMessage.SUBSCRIPTION_PERIOD_DUPLICATE);
        });
        Map<String, Object> before = id == null ? Map.of() : periodState(period);
        period.setMonths(request.getMonths());
        period.setDiscountPercent(request.getDiscountPercent());
        period.setActive(request.getActive() == null || request.getActive());
        period = periodRepository.saveAndFlush(period);
        auditService.record(actor, id == null ? "BILLING_PERIOD_CREATE" : "BILLING_PERIOD_UPDATE", "BILLING_PERIOD",
                period.getId(), before, periodState(period));
        return BillingPeriodResponse.from(period);
    }

    @Transactional(readOnly = true)
    public PageResponse<CompanySubscriptionResponse> search(SubscriptionFilterRequest request) {
        access.requireAdmin(PaymentPermission.PAYMENT_ADMIN_READ);
        SubscriptionFilterRequest filter = request == null ? new SubscriptionFilterRequest() : request;
        Page<CompanySubscription> page = subscriptionRepository.findAll(filter.toSpecification(), filter.toPageable());
        Map<Long, String> names = companyNames(page.map(CompanySubscription::getCompanyId).getContent());
        return PageResponse.from(page.map(s -> CompanySubscriptionResponse.forAdmin(s, names.get(s.getCompanyId()))));
    }

    /** Gói hiện tại + hạn mức + lịch sử của một công ty. */
    @Transactional(readOnly = true)
    public CompanySubscriptionDetailResponse company(Long companyId) {
        access.requireAdmin(PaymentPermission.PAYMENT_ADMIN_READ);
        Company company = companyRepository.findById(companyId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.COMPANY_NOT_FOUND_FOR_SUBSCRIPTION));
        return CompanySubscriptionDetailResponse.builder()
                .current(subscriptionService.overview(companyId, company.getName()))
                .history(subscriptionRepository.findAllByCompanyIdOrderByStartsAtDescIdDesc(companyId).stream()
                        .map(s -> CompanySubscriptionResponse.forAdmin(s, company.getName())).toList())
                .build();
    }

    /** Tặng gói / gia hạn cùng gói / nâng lên gói cao hơn, 0đ; không hạ gói giữa kỳ. */
    @Transactional
    public CompanySubscriptionResponse grant(SubscriptionGrantRequest request) {
        User actor = access.beginMutation(PaymentPermission.PAYMENT_ADMIN_WALLET_ADJUST);
        Company company = companyRepository.findById(request.getCompanyId())
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.COMPANY_NOT_FOUND_FOR_SUBSCRIPTION));
        String reason = request.getReason().trim();
        if (reason.length() < 10) throw new BadRequestException(ErrorMessage.SUBSCRIPTION_GRANT_REASON_REQUIRED);
        CompanySubscription subscription = subscriptionService.grant(company.getId(), request.getPlanCode(),
                request.getMonths(), reason, actor.getId());
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("companyId", company.getId());
        after.put("subscriptionId", subscription.getId());
        after.put("planCode", subscription.getPlanCode());
        after.put("months", request.getMonths());
        after.put("endsAt", subscription.getEndsAt().toString());
        after.put("reason", reason);
        auditService.record(actor, "SUBSCRIPTION_GRANT", "COMPANY_SUBSCRIPTION", subscription.getId(), Map.of(), after);
        return CompanySubscriptionResponse.forAdmin(subscription, company.getName());
    }

    private Map<Long, String> companyNames(List<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        return companyRepository.findAllById(ids.stream().distinct().toList()).stream()
                .filter(company -> company.getName() != null)
                .collect(Collectors.toMap(Company::getId, Company::getName, (a, b) -> a));
    }

    private static Map<String, Object> planState(SubscriptionPlan plan) {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("code", plan.getCode());
        state.put("name", plan.getName());
        state.put("monthlyPrice", plan.getMonthlyPrice());
        state.put("postQuota", plan.getPostQuota());
        state.put("featuredQuota", plan.getFeaturedQuota());
        state.put("featuredDays", plan.getFeaturedDays());
        state.put("interviewMinutes", plan.getInterviewMinutes());
        state.put("postVisibleDays", plan.getPostVisibleDays());
        state.put("listingPriority", plan.getListingPriority());
        state.put("badgeLabel", plan.getBadgeLabel());
        state.put("active", plan.isActive());
        return state;
    }

    private static Map<String, Object> periodState(BillingPeriod period) {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("months", period.getMonths());
        state.put("discountPercent", period.getDiscountPercent());
        state.put("active", period.isActive());
        return state;
    }
}
