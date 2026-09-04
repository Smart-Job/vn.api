package org.backend.lookup.repository;

import org.backend.lookup.entity.LookupValue;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface LookupValueRepository extends JpaRepository<LookupValue, Long> {

    List<LookupValue> findByTypeAndActiveTrueOrderByDisplayOrderAscNameAsc(String type);

    List<LookupValue> findByTypeAndCodeInAndActiveTrue(String type, Collection<String> codes);
}
