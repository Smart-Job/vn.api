package org.backend.company.repository;

import org.backend.company.entity.Company;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CompanyRepository extends JpaRepository<Company, Long> {

    boolean existsByOwnerId(Long ownerId);

    boolean existsByTaxCodeIgnoreCaseAndIdNot(String taxCode, Long id);

    Optional<Company> findByOwnerId(Long ownerId);
}
