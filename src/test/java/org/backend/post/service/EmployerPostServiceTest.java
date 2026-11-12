package org.backend.post.service;

import org.backend.address.dto.request.AddressRequest;
import org.backend.address.entity.Address;
import org.backend.address.entity.Province;
import org.backend.address.entity.Ward;
import org.backend.address.repository.AddressRepository;
import org.backend.address.repository.ProvinceRepository;
import org.backend.address.repository.WardRepository;
import org.backend.address.service.impl.AddressServiceImpl;
import org.backend.application.repository.ApplicationRepository;
import org.backend.application.enums.ApplicationStatus;
import org.backend.company.entity.Company;
import org.backend.company.enums.CompanyVerificationStatus;
import org.backend.company.repository.CompanyRepository;
import org.backend.lookup.repository.LookupValueRepository;
import org.backend.lookup.service.LookupService;
import org.backend.post.dto.request.CreateEmployerPostRequest;
import org.backend.post.dto.request.EmployerPostRequest;
import org.backend.post.dto.request.EmployerSalaryRequest;
import org.backend.post.dto.request.UpdateEmployerPostRequest;
import org.backend.post.dto.request.UpdateEmployerPostStatusRequest;
import org.backend.post.entity.EmployerPost;
import org.backend.post.entity.EmployerPostSalary;
import org.backend.post.entity.RecruitmentRound;
import org.backend.post.event.AdminPostRiskReviewRequestedEvent;
import org.backend.post.repository.SimilarPostRepository;
import org.backend.post.repository.RecruitmentRoundRepository;
import org.backend.post.enums.PostStatus;
import org.backend.post.enums.SalaryMode;
import org.backend.post.repository.EmployerPostRepository;
import org.backend.post.service.impl.EmployerPostServiceImpl;
import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;
import org.backend.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Instant;
import java.util.Optional;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

class EmployerPostServiceTest {
    private static final Province HANOI = Province.builder().code(1L).name("Thành phố Hà Nội").build();
    private static final Ward LANG_HA = Ward.builder().code(100L).name("Phường Láng Hạ").province(HANOI).build();
    private static final Ward BA_DINH = Ward.builder().code(101L).name("Phường Ba Đình").province(HANOI).build();

    private final EmployerPostRepository posts = mock(EmployerPostRepository.class);
    private final CompanyRepository companies = mock(CompanyRepository.class);
    private final UserService users = mock(UserService.class);
    private final AddressRepository addressRepository = mock(AddressRepository.class);
    private final ProvinceRepository provinces = mock(ProvinceRepository.class);
    private final WardRepository wards = mock(WardRepository.class);
    private final org.backend.post.service.PostPublicationPolicy publication = mock(org.backend.post.service.PostPublicationPolicy.class);
    private final org.backend.payment.service.PostPublishingService publishing = mock(org.backend.payment.service.PostPublishingService.class);
    private final SimilarPostRepository similarPosts = mock(SimilarPostRepository.class);
    private final RecruitmentRoundRepository rounds = mock(RecruitmentRoundRepository.class);
    private final ApplicationRepository applications = mock(ApplicationRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private EmployerPostService service;

    private final User employer = User.builder().id(7L).role(UserRole.EMPLOYER).build();
    private Address companyAddress;
    private Company company;

    @BeforeEach
    void setUp() {
        service = new EmployerPostServiceImpl(publication, posts, companies, users, mock(LookupValueRepository.class),
                mock(LookupService.class), new AddressServiceImpl(addressRepository, provinces, wards),
                applications, publishing, mock(org.backend.payment.service.PostStatsService.class),
                new org.backend.payment.config.PaymentProperties(), mock(org.backend.lookup.service.JobCategoryCatalog.class),
                similarPosts, rounds, events);

        companyAddress = address(1L, "Số 1 Láng Hạ", LANG_HA);
        company = Company.builder().id(3L).owner(employer).address(companyAddress)
                .verificationStatus(CompanyVerificationStatus.VERIFIED).build();

        when(users.getCurrentUserLogin()).thenReturn(employer);
        when(companies.findByOwnerId(employer.getId())).thenReturn(Optional.of(company));
        when(provinces.findByCode(HANOI.getCode())).thenReturn(Optional.of(HANOI));
        when(wards.findByCode(LANG_HA.getCode())).thenReturn(Optional.of(LANG_HA));
        when(wards.findByCode(BA_DINH.getCode())).thenReturn(Optional.of(BA_DINH));
        when(addressRepository.save(any(Address.class))).thenAnswer(inv -> inv.getArgument(0));
        when(posts.save(any(EmployerPost.class))).thenAnswer(inv -> inv.getArgument(0));
        when(posts.saveAndFlush(any(EmployerPost.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void createWithoutLocationCopiesCompanyAddressIntoNewRow() {
        service.createEmployerPost(fill(new CreateEmployerPostRequest(), null));

        EmployerPost saved = savedPost();
        assertNotSame(companyAddress, saved.getLocation());
        assertEquals(companyAddress.getDetailAddress(), saved.getLocation().getDetailAddress());
        assertSame(LANG_HA, saved.getLocation().getWard());
        assertSame(HANOI, saved.getLocation().getProvince());
    }

    @Test
    void newEmbeddedSalaryUsesPostId() {
        when(posts.save(any(EmployerPost.class))).thenAnswer(inv -> {
            EmployerPost post = inv.getArgument(0);
            post.setId(77L);
            return post;
        });

        service.createEmployerPost(fill(new CreateEmployerPostRequest(), null));

        assertEquals(77L, savedPost().getSalary().getId());
    }

    @Test
    void deletedLegacySalaryIsNotReturnedAndCanBeReplaced() {
        EmployerPost post = EmployerPost.builder().id(77L).build();
        EmployerPostSalary old = new EmployerPostSalary();
        old.setId(99L);
        post.setSalary(old);
        post.setSalaryDeleted(true);
        assertEquals(null, post.getSalary());

        EmployerPostSalary replacement = new EmployerPostSalary();
        post.setSalary(replacement);
        assertEquals(77L, post.getSalary().getId());
    }

    @Test
    void createIgnoresLocationIdOfAnotherRecord() {
        Address foreign = address(99L, "Địa chỉ công ty khác", LANG_HA);

        service.createEmployerPost(fill(new CreateEmployerPostRequest(), location(foreign.getId(), "Tầng 5")));

        EmployerPost saved = savedPost();
        assertNotSame(foreign, saved.getLocation());
        assertEquals("Tầng 5", saved.getLocation().getDetailAddress());
        assertEquals("Địa chỉ công ty khác", foreign.getDetailAddress());
        verify(addressRepository, never()).findById(anyLong());
    }

    @Test
    void updateIgnoresLocationIdOfAnotherRecord() {
        Address own = address(10L, "Địa chỉ tin", LANG_HA);
        Address foreign = address(99L, "Địa chỉ công ty khác", LANG_HA);
        EmployerPost post = ownedPost(own);

        service.updateEmployerPost(post.getId(), fill(new UpdateEmployerPostRequest(), location(foreign.getId(), "Tầng 5")));

        assertSame(own, post.getLocation());
        assertEquals("Tầng 5", own.getDetailAddress());
        assertSame(BA_DINH, own.getWard());
        assertEquals("Địa chỉ công ty khác", foreign.getDetailAddress());
        assertSame(LANG_HA, foreign.getWard());
        verify(addressRepository, never()).findById(anyLong());
    }

    @Test
    void updateLocationSharedWithCompanyWritesNewRowAndKeepsCompanyAddress() {
        EmployerPost post = ownedPost(companyAddress);

        service.updateEmployerPost(post.getId(), fill(new UpdateEmployerPostRequest(), location(null, "Tầng 5")));

        assertNotSame(companyAddress, post.getLocation());
        assertEquals("Tầng 5", post.getLocation().getDetailAddress());
        assertSame(company.getAddress(), companyAddress);
        assertEquals("Số 1 Láng Hạ", companyAddress.getDetailAddress());
        assertSame(LANG_HA, companyAddress.getWard());
    }

    @Test
    void updateWithoutLocationKeepsCurrentLocation() {
        Address own = address(10L, "Địa chỉ tin", LANG_HA);
        EmployerPost post = ownedPost(own);

        service.updateEmployerPost(post.getId(), fill(new UpdateEmployerPostRequest(), null));

        assertSame(own, post.getLocation());
        assertEquals("Địa chỉ tin", own.getDetailAddress());
        verify(addressRepository, never()).save(any(Address.class));
    }

    @Test
    void closingAndReopeningPostCreatesSeparateRecruitmentRound() {
        EmployerPost post = ownedPost(companyAddress);
        post.setStatus(PostStatus.ACTIVE);
        post.setRecruitmentRound(1);
        post.setTitle("Java developer");
        post.setDescription("Mô tả");
        post.setPositions(1);
        EmployerPostSalary salary = new EmployerPostSalary();
        salary.setSalaryMode(SalaryMode.FIXED);
        salary.setAmount(1000);
        post.setSalary(salary);
        RecruitmentRound first = RecruitmentRound.builder().post(post).number(1).positions(1).build();
        when(rounds.findByPost_IdAndNumber(20L, 1)).thenReturn(Optional.of(first));

        service.updateEmployerPostStatus(20L, new UpdateEmployerPostStatusRequest(PostStatus.CLOSED));
        assertEquals(PostStatus.CLOSED, post.getStatus());
        assertEquals(1, post.getRecruitmentRound());
        assertTrue(first.getClosedAt() != null);

        service.updateEmployerPostStatus(20L, new UpdateEmployerPostStatusRequest(PostStatus.ACTIVE));
        assertEquals(PostStatus.ACTIVE, post.getStatus());
        assertEquals(2, post.getRecruitmentRound());
        ArgumentCaptor<RecruitmentRound> opened = ArgumentCaptor.forClass(RecruitmentRound.class);
        verify(rounds).save(opened.capture());
        assertEquals(2, opened.getValue().getNumber());
        assertEquals(1, opened.getValue().getPositions());

        service.updateEmployerPostStatus(20L, new UpdateEmployerPostStatusRequest(PostStatus.ACTIVE));
        assertEquals(2, post.getRecruitmentRound());
        verify(rounds, times(1)).save(any(RecruitmentRound.class));
        verify(events, times(1)).publishEvent(any(AdminPostRiskReviewRequestedEvent.class));
    }

    @Test
    void reopeningExpiredActivePostCreatesRoundAndRequestsRiskReview() {
        EmployerPost post = ownedPost(companyAddress);
        post.setStatus(PostStatus.ACTIVE);
        post.setRecruitmentRound(1);
        post.setTitle("Java developer");
        post.setDescription("Mô tả");
        post.setPositions(1);
        post.setExpireDate(Instant.now().minusSeconds(3600));
        EmployerPostSalary salary = new EmployerPostSalary();
        salary.setSalaryMode(SalaryMode.FIXED);
        salary.setAmount(1000);
        post.setSalary(salary);
        RecruitmentRound first = RecruitmentRound.builder().post(post).number(1).positions(1).build();
        when(rounds.findByPost_IdAndNumber(20L, 1)).thenReturn(Optional.of(first));

        service.updateEmployerPostStatus(20L, new UpdateEmployerPostStatusRequest(PostStatus.ACTIVE));

        assertEquals(2, post.getRecruitmentRound());
        assertEquals("EXPIRED", first.getCloseReason());
        verify(rounds).save(any(RecruitmentRound.class));
        verify(events).publishEvent(any(AdminPostRiskReviewRequestedEvent.class));
    }

    @Test
    void loweringPositionsToHiredCountClosesCurrentRound() {
        EmployerPost post = ownedPost(companyAddress);
        post.setStatus(PostStatus.ACTIVE);
        post.setRecruitmentRound(1);
        post.setPositions(2);
        RecruitmentRound round = RecruitmentRound.builder().post(post).number(1).positions(2).build();
        when(rounds.findByPost_IdAndNumber(20L, 1)).thenReturn(Optional.of(round));
        when(applications.countByPost_IdAndRecruitmentRoundAndStatus(20L, 1, ApplicationStatus.HIRED))
                .thenReturn(1L);

        service.updateEmployerPost(20L, fill(new UpdateEmployerPostRequest(), null));

        assertEquals(PostStatus.CLOSED, post.getStatus());
        assertEquals("FILLED", round.getCloseReason());
        assertEquals(1, round.getPositions());
    }

    @Test
    void similarJobsPreserveRankingAndDropPostsNoLongerOpen() {
        EmployerPost source = EmployerPost.builder().id(20L).company(company).status(PostStatus.ACTIVE).build();
        EmployerPost first = EmployerPost.builder().id(21L).company(company).status(PostStatus.ACTIVE).build();
        EmployerPost second = EmployerPost.builder().id(22L).company(company).status(PostStatus.ACTIVE).build();
        when(posts.findById(20L)).thenReturn(Optional.of(source));
        when(publication.isContentCurrent(source)).thenReturn(true);
        when(similarPosts.findSimilarPostIds(20L, 6)).thenReturn(List.of(22L, 20L, 23L, 21L));
        when(posts.findAll(any(org.springframework.data.jpa.domain.Specification.class)))
                .thenReturn(List.of(first, source, second));

        assertEquals(List.of(22L, 21L), service.findSimilarPublicPosts(20L, 6)
                .stream().map(org.backend.post.dto.response.EmployerPostResponse::getId).toList());
    }

    @Test
    void hiddenSourceCannotExposeSimilarJobs() {
        EmployerPost source = EmployerPost.builder().id(20L).company(company).status(PostStatus.ACTIVE).build();
        when(posts.findById(20L)).thenReturn(Optional.of(source));
        when(publication.isContentCurrent(source)).thenReturn(false);

        assertThrows(org.backend.common.exception.ResourceNotFoundException.class,
                () -> service.findSimilarPublicPosts(20L, 6));
        verify(similarPosts, never()).findSimilarPostIds(anyLong(), anyInt());
    }

    private EmployerPost ownedPost(Address location) {
        EmployerPost post = EmployerPost.builder().id(20L).employer(employer).company(company)
                .status(PostStatus.DRAFT).location(location).build();
        when(posts.findById(post.getId())).thenReturn(Optional.of(post));
        when(publication.lockPost(post.getId())).thenReturn(post);
        return post;
    }

    private EmployerPost savedPost() {
        ArgumentCaptor<EmployerPost> captor = ArgumentCaptor.forClass(EmployerPost.class);
        verify(posts).save(captor.capture());
        return captor.getValue();
    }

    private static <T extends EmployerPostRequest> T fill(T request, AddressRequest location) {
        request.setTitle("Java developer");
        request.setDescription("Mô tả");
        request.setPositions(1);
        request.setSalary(new EmployerSalaryRequest(null, null, 1000, "VND", null, SalaryMode.FIXED, null));
        request.setLocation(location);
        return request;
    }

    private static AddressRequest location(Long id, String detail) {
        return AddressRequest.builder().id(id).detailAddress(detail)
                .provinceCode(HANOI.getCode()).wardCode(BA_DINH.getCode()).build();
    }

    private static Address address(Long id, String detail, Ward ward) {
        return Address.builder().id(id).detailAddress(detail).ward(ward).province(ward.getProvince()).build();
    }
}
