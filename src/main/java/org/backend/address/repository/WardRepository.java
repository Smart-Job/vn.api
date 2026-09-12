package org.backend.address.repository;

import org.backend.address.entity.Ward;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface WardRepository extends JpaRepository<Ward, Long> {

    Optional<Ward> findByCode(Long code);

    List<Ward> findAllByCodeIn(Collection<Long> codes);

    List<Ward> findByProvince_CodeOrderByNameAsc(Long provinceCode);
}
