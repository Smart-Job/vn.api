package org.backend.company.entity;

import jakarta.persistence.Column;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Convert;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.backend.address.entity.Address;
import org.backend.common.entity.SoftDeleteEntity;
import org.backend.common.persistence.StringListJsonConverter;
import org.backend.company.enums.CompanyType;
import org.backend.company.enums.CompanyVerificationStatus;
import org.backend.user.entity.User;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "companies")
public class Company extends SoftDeleteEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_user_id", nullable = false, unique = true)
    private User owner;

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private CompanyType companyType;

    @Column(unique = true, length = 50)
    private String taxCode;

    @Column(length = 150)
    private String name;

    @Column(length = 150)
    private String tradeName;

    @Builder.Default
    @Column(nullable = false)
    private boolean tradeNameSameAsRegisteredName = false;

    @Column(length = 500)
    private String tradeLicenseUrl;

    @Column(length = 255)
    private String website;

    @Builder.Default
    @Column(nullable = false)
    private boolean noWebsite = false;

    @Builder.Default
    @Convert(converter = StringListJsonConverter.class)
    @Column(name = "activity_field_codes", columnDefinition = "TEXT", nullable = false)
    private List<String> activityFieldCodes = new ArrayList<>();

    @Column(length = 50)
    private String mainActivityCode;

    @Column(length = 100)
    private String market;

    @Column(length = 100)
    private String targetCustomers;

    @Column(length = 30)
    private String phone;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "address_id")
    private Address address;

    @Column(length = 500)
    private String logoUrl;

    @Builder.Default
    @Column(nullable = false)
    private boolean noLogo = false;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(columnDefinition = "TEXT")
    private String employeeBenefits;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private CompanyVerificationStatus verificationStatus = CompanyVerificationStatus.NOT_SUBMITTED;

    @Builder.Default
    @ElementCollection
    @CollectionTable(name = "company_images", joinColumns = @JoinColumn(name = "company_id"))
    @OrderColumn(name = "display_order")
    @Column(name = "image_url", length = 500, nullable = false)
    private List<String> imageUrls = new ArrayList<>();
}
