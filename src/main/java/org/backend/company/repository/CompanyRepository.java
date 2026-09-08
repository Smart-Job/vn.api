package org.backend.company.repository;

import org.backend.company.entity.Company;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface CompanyRepository extends JpaRepository<Company, Long>, JpaSpecificationExecutor<Company> {

    boolean existsByOwnerId(Long ownerId);

    boolean existsByTaxCodeIgnoreCaseAndIdNot(String taxCode, Long id);

    Optional<Company> findByOwnerId(Long ownerId);

    @EntityGraph(attributePaths = {"owner", "address", "address.province", "address.ward"})
    Optional<Company> findWithOwnerAndAddressById(Long id);
}
