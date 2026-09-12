package org.backend.address.repository;

import org.backend.address.entity.Province;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ProvinceRepository extends JpaRepository<Province, Long> {

    Optional<Province> findByCode(Long code);

    List<Province> findAllByOrderByNameAsc();
}
