package org.backend.payment.service;

import lombok.RequiredArgsConstructor;
import org.backend.common.cache.CacheConfig;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ForbiddenException;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.payment.dto.response.PostPaymentResultResponse;
import org.backend.payment.entity.PostFeaturedPeriod;
import org.backend.payment.entity.PostPublication;
import org.backend.payment.enums.SubscriptionFeature;
import org.backend.payment.enums.UsageRefType;
import org.backend.payment.repository.PostFeaturedPeriodRepository;
import org.backend.payment.repository.PostPublicationRepository;
import org.backend.post.entity.EmployerPost;
import org.backend.post.enums.PostStatus;
import org.backend.post.repository.EmployerPostRepository;
import org.backend.post.service.PostPublicationPolicy;
import org.backend.user.entity.User;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Objects;

/**
 * Đăng tin và đẩy nổi bật theo hạn mức gói (vip-subscription-design.md §3.3, §3.4).
 *
 * <p>Thứ tự khóa: company → subscription → post. {@code paid_until} (hết thời hạn hiển thị) / {@code featured_until}
 * luôn đọc lại dưới khóa và chỉ ghi bằng UPDATE trực tiếp, nên hai request đăng cùng lúc chỉ tốn một lượt.
 */
@Service
@RequiredArgsConstructor
public class PostPublishingService {
    private static final long DAY_SECONDS = Duration.ofDays(1).toSeconds();

    private final SubscriptionService subscriptionService;
    private final PostPublicationRepository publicationRepository;
    private final PostFeaturedPeriodRepository featuredRepository;
    private final EmployerPostRepository postRepository;
    private final PostPublicationPolicy publicationPolicy;
    private final PaymentAccess access;
    private final Clock clock;

    private record LockedState(Instant paidUntil, Instant featuredUntil) {
    }

    /**
     * Gọi từ {@code EmployerPostServiceImpl} khi tin chuyển sang ACTIVE từ trạng thái khác (POST / PUT / PATCH).
     * Còn thời hạn hiển thị → mở lại không tốn lượt; hết hạn / chưa đăng lần nào → dùng 1 lượt đăng tin, tin hiển thị
     * đúng số ngày của gói hiện tại.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void publishOrReopen(EmployerPost post, User actor) {
        Long companyId = post.getCompany().getId();
        EffectivePlan plan = subscriptionService.lockEffective(companyId);
        LockedState state = lockPost(post);
        if (!publicationPolicy.isAllowed(post.getId())) {
            throw new BadRequestException(ErrorMessage.EMPLOYER_POST_MODERATION_BLOCKED);
        }
        Instant now = clock.instant();
        if (state.paidUntil() != null && state.paidUntil().isAfter(now)) {
            clampExpireDate(post, now);
            return;
        }
        Instant end = now.plus(plan.postVisibleDays(), ChronoUnit.DAYS);
        PostPublication publication = publicationRepository.saveAndFlush(PostPublication.builder()
                .postId(post.getId()).companyId(companyId).subscriptionId(plan.subscriptionId()).planCode(plan.planCode())
                .visibleDays(plan.postVisibleDays()).startsAt(now).endsAt(end)
                .createdByUserId(actor == null ? null : actor.getId()).build());
        subscriptionService.consume(plan, companyId, SubscriptionFeature.POST_PUBLISH, 1, UsageRefType.POST_PUBLICATION,
                publication.getId(), actor == null ? null : actor.getId());
        postRepository.startPublication(post.getId(), end, plan.listingPriority(), plan.planCode());
        post.setPaidUntil(end);
        post.setListingPriority(plan.listingPriority());
        post.setPlanCode(plan.planCode());
        post.setActiveDate(now);
        if (post.getExpireDate() == null || !post.getExpireDate().isAfter(now) || post.getExpireDate().isAfter(end)) {
            post.setExpireDate(end);
        }
    }

    /** PUT giữ ACTIVE: không tốn lượt, chỉ kiểm hạn nhận hồ sơ không vượt thời hạn hiển thị. */
    public void ensureWithinPaidPeriod(EmployerPost post) {
        Instant paidUntil = post.getPaidUntil();
        if (paidUntil == null) return;
        if (post.getExpireDate() == null) {
            post.setExpireDate(paidUntil);
        } else if (post.getExpireDate().isAfter(paidUntil)) {
            throw new BadRequestException(ErrorMessage.EMPLOYER_POST_EXPIRE_DATE_EXCEEDS_PAID_PERIOD, paidUntil.toString());
        }
    }

    /** Dùng 1 lượt nổi bật: tin nổi bật {@code featuredDays} ngày (nối tiếp nếu đang nổi bật), không vượt thời hạn hiển thị. */
    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.PUBLIC_POST_SEARCH, CacheConfig.PUBLIC_POST_DETAIL}, allEntries = true)
    public PostPaymentResultResponse feature(Long postId) {
        PaymentAccess.Actor actor = access.currentVerifiedEmployer();
        EmployerPost post = ownedPost(postId, actor);
        Long companyId = actor.companyId();
        EffectivePlan plan = subscriptionService.lockEffective(companyId);
        LockedState state = lockPost(post);
        Instant now = clock.instant();
        if (!isOpen(post, state, now)) {
            throw new BadRequestException(ErrorMessage.FEATURED_POST_NOT_OPEN);
        }

        Instant featuredStart = now;
        Instant previousFeaturedUntil = state.featuredUntil();
        if (previousFeaturedUntil != null && previousFeaturedUntil.isAfter(now)) {
            featuredStart = previousFeaturedUntil;
        }

        int featuredDays = plan.featuredDays();
        Instant featuredEnd = featuredStart.plus(featuredDays, ChronoUnit.DAYS);
        Instant paidUntil = state.paidUntil();
        if (featuredEnd.isAfter(paidUntil)) {
            long remainingPublicationDays = remainingDays(paidUntil, now);
            Map<String, Object> errorData = Map.of(
                    "remainingPublicationDays", remainingPublicationDays,
                    "featuredDays", featuredDays);
            throw new BadRequestException(ErrorMessage.FEATURED_EXCEEDS_PUBLICATION,
                    String.valueOf(remainingPublicationDays), String.valueOf(featuredDays))
                    .withData(errorData);
        }

        PostFeaturedPeriod newPeriod = PostFeaturedPeriod.builder()
                .postId(postId)
                .companyId(companyId)
                .subscriptionId(plan.subscriptionId())
                .planCode(plan.planCode())
                .durationDays(featuredDays)
                .startsAt(featuredStart)
                .endsAt(featuredEnd)
                .createdByUserId(actor.user().getId())
                .build();
        PostFeaturedPeriod savedPeriod = featuredRepository.saveAndFlush(newPeriod);

        subscriptionService.consume(plan, companyId, SubscriptionFeature.FEATURED, 1,
                UsageRefType.FEATURED_PERIOD, savedPeriod.getId(), actor.user().getId());
        postRepository.startFeatured(postId, featuredEnd);
        post.setFeaturedUntil(featuredEnd);

        long featuredUsed = subscriptionService.used(companyId, plan, SubscriptionFeature.FEATURED);
        return PostPaymentResultResponse.builder()
                .postId(postId)
                .planCode(plan.planCode())
                .startsAt(featuredStart)
                .endsAt(featuredEnd)
                .paidUntil(paidUntil)
                .featuredUntil(featuredEnd)
                .featuredLimit(plan.featuredQuota())
                .featuredUsed(featuredUsed)
                .resetAt(plan.cycle().end())
                .build();
    }

    // ------------------------------------------------------------------------------------------------------------

    /** Khóa post và đọc lại thời hạn hiển thị / hạn nổi bật mới nhất (company đã bị khóa trước đó). */
    private LockedState lockPost(EmployerPost post) {
        EmployerPostRepository.PublicationState locked = postRepository.lockPublicationState(post.getId());
        LockedState state = new LockedState(locked.getPaidUntil(), locked.getFeaturedUntil());
        post.setPaidUntil(state.paidUntil());
        post.setFeaturedUntil(state.featuredUntil());
        return state;
    }

    private boolean isOpen(EmployerPost post, LockedState state, Instant now) {
        return post.getStatus() == PostStatus.ACTIVE
                && state.paidUntil() != null && state.paidUntil().isAfter(now)
                && (post.getExpireDate() == null || post.getExpireDate().isAfter(now))
                && publicationPolicy.isAllowed(post.getId());
    }

    private void clampExpireDate(EmployerPost post, Instant now) {
        Instant paidUntil = post.getPaidUntil();
        if (post.getExpireDate() == null || !post.getExpireDate().isAfter(now) || post.getExpireDate().isAfter(paidUntil)) {
            post.setExpireDate(paidUntil);
        }
        if (post.getActiveDate() == null) post.setActiveDate(now);
    }

    private EmployerPost ownedPost(Long postId, PaymentAccess.Actor actor) {
        EmployerPost post = postRepository.findById(postId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.EMPLOYER_POST_NOT_FOUND));
        if (post.getCompany() == null || !Objects.equals(post.getCompany().getId(), actor.companyId())) {
            throw new ForbiddenException(ErrorMessage.EMPLOYER_POST_ACCESS_DENIED);
        }
        return post;
    }

    private static long remainingDays(Instant paidUntil, Instant now) {
        if (paidUntil == null || !paidUntil.isAfter(now)) return 0;
        return Math.max(0, Duration.between(now, paidUntil).toSeconds() / DAY_SECONDS);
    }
}
