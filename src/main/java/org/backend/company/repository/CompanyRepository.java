package org.backend.company.repository;

import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import org.backend.company.entity.Company;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CompanyRepository extends JpaRepository<Company, Long>, JpaSpecificationExecutor<Company> {

    interface PublicCard {
        Long getId();
        String getName();
        String getTradeName();
        String getLogoUrl();
        Long getProvinceCode();
        String getProvinceName();
    }

    @Query("""
            select c.id as id, c.name as name, c.tradeName as tradeName, c.logoUrl as logoUrl,
                   province.code as provinceCode, province.name as provinceName
            from Company c
            left join c.address address
            left join address.province province
            where c.id in :ids
            """)
    List<PublicCard> findPublicCardsByIds(@Param("ids") Collection<Long> ids);

    interface AdminOwnerSummary {
        Long getOwnerId(); Long getCompanyId(); String getCompanyName();
    }
    @Query("select c.owner.id as ownerId, c.id as companyId, c.name as companyName from Company c where c.owner.id in :ids")
    java.util.List<AdminOwnerSummary> findAdminSummariesByOwnerIds(@Param("ids") java.util.Collection<Long> ids);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Company c where c.id = :id")
    Optional<Company> findForUpdate(@Param("id") Long id);

    boolean existsByOwnerId(Long ownerId);

    boolean existsByTaxCodeIgnoreCaseAndIdNot(String taxCode, Long id);

    Optional<Company> findByOwnerId(Long ownerId);

    @EntityGraph(attributePaths = {"owner", "address", "address.province", "address.ward"})
    Optional<Company> findWithOwnerAndAddressById(Long id);
}
