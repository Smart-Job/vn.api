package org.backend.company.service;

import org.backend.address.dto.request.AddressRequest;
import org.backend.address.entity.Address;
import org.backend.address.entity.Province;
import org.backend.address.entity.Ward;
import org.backend.address.repository.AddressRepository;
import org.backend.address.repository.ProvinceRepository;
import org.backend.address.repository.WardRepository;
import org.backend.address.service.impl.AddressServiceImpl;
import org.backend.application.repository.ApplicationRepository;
import org.backend.company.dto.request.UpdateCompanyRequest;
import org.backend.company.entity.Company;
import org.backend.company.enums.CompanyType;
import org.backend.company.repository.CompanyRepository;
import org.backend.company.repository.CompanyVerificationHistoryRepository;
import org.backend.company.repository.CompanyVerificationRequestRepository;
import org.backend.company.service.impl.CompanyServiceImpl;
import org.backend.file.repository.CommonFileRepository;
import org.backend.lookup.constant.LookupTypes;
import org.backend.lookup.entity.LookupValue;
import org.backend.lookup.repository.LookupValueRepository;
import org.backend.post.repository.EmployerPostRepository;
import org.backend.user.entity.User;
import org.backend.user.enums.UserRole;
import org.backend.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CompanyServiceTest {
    private static final Province HANOI = Province.builder().code(1L).name("Thành phố Hà Nội").build();
    private static final Ward LANG_HA = Ward.builder().code(100L).name("Phường Láng Hạ").province(HANOI).build();
    private static final Ward BA_DINH = Ward.builder().code(101L).name("Phường Ba Đình").province(HANOI).build();

    private final CompanyRepository companies = mock(CompanyRepository.class);
    private final LookupValueRepository lookups = mock(LookupValueRepository.class);
    private final UserService users = mock(UserService.class);
    private final AddressRepository addressRepository = mock(AddressRepository.class);
    private final ProvinceRepository provinces = mock(ProvinceRepository.class);
    private final WardRepository wards = mock(WardRepository.class);
    private CompanyService service;

    private final User employer = User.builder().id(7L).role(UserRole.EMPLOYER).build();

    @BeforeEach
    void setUp() {
        service = new CompanyServiceImpl(mock(org.backend.role.service.AdminAccessPolicy.class), mock(org.backend.audit.AdminAuditService.class), companies, lookups, mock(CompanyVerificationRequestRepository.class),
                mock(CompanyVerificationHistoryRepository.class), users,
                new AddressServiceImpl(addressRepository, provinces, wards), mock(CommonFileRepository.class),
                mock(EmployerPostRepository.class), mock(ApplicationRepository.class), mock(CompanyAdminProjection.class));

        when(users.getCurrentUserLogin()).thenReturn(employer);
        when(lookups.findForSelection(eq(LookupTypes.COMPANY_ACTIVITY), any()))
                .thenReturn(List.of(LookupValue.builder().type(LookupTypes.COMPANY_ACTIVITY).code("IT").build()));
        when(provinces.findByCode(HANOI.getCode())).thenReturn(Optional.of(HANOI));
        when(wards.findByCode(BA_DINH.getCode())).thenReturn(Optional.of(BA_DINH));
        when(addressRepository.save(any(Address.class))).thenAnswer(inv -> inv.getArgument(0));
        when(companies.save(any(Company.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void updateIgnoresAddressIdOfAnotherRecord() {
        Address own = address(1L, "Số 1 Láng Hạ");
        Address foreign = address(99L, "Địa chỉ công ty khác");
        Company company = Company.builder().id(3L).owner(employer).address(own).build();
        when(companies.findByOwnerId(employer.getId())).thenReturn(Optional.of(company));
        when(companies.findForUpdate(3L)).thenReturn(Optional.of(company));

        service.updateCurrentEmployerCompany(request(foreign.getId()));

        assertSame(own, company.getAddress());
        assertEquals("Tầng 5", own.getDetailAddress());
        assertSame(BA_DINH, own.getWard());
        assertEquals("Địa chỉ công ty khác", foreign.getDetailAddress());
        assertSame(LANG_HA, foreign.getWard());
        verify(addressRepository, never()).findById(anyLong());
    }

    @Test
    void firstUpdateIgnoresAddressIdAndCreatesNewRow() {
        Address foreign = address(99L, "Địa chỉ công ty khác");
        Company company = Company.builder().id(3L).owner(employer).build();
        when(companies.findByOwnerId(employer.getId())).thenReturn(Optional.of(company));
        when(companies.findForUpdate(3L)).thenReturn(Optional.of(company));

        service.updateCurrentEmployerCompany(request(foreign.getId()));

        assertNotSame(foreign, company.getAddress());
        assertEquals("Tầng 5", company.getAddress().getDetailAddress());
        assertEquals("Địa chỉ công ty khác", foreign.getDetailAddress());
        verify(addressRepository, never()).findById(anyLong());
    }

    private static UpdateCompanyRequest request(Long addressId) {
        return UpdateCompanyRequest.builder()
                .companyType(CompanyType.ENTERPRISE)
                .taxCode("0101234567")
                .name("SmartHire")
                .activityFieldCodes(List.of("IT"))
                .mainActivityCode("IT")
                .noLogo(true)
                .description("Mô tả")
                .address(AddressRequest.builder().id(addressId).detailAddress("Tầng 5")
                        .provinceCode(HANOI.getCode()).wardCode(BA_DINH.getCode()).build())
                .build();
    }

    private static Address address(Long id, String detail) {
        return Address.builder().id(id).detailAddress(detail).ward(LANG_HA).province(HANOI).build();
    }
}
