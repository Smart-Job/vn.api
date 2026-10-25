package org.backend.lookup.repository;

import org.backend.lookup.entity.LookupValue;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface LookupValueRepository extends JpaRepository<LookupValue, Long>, org.springframework.data.jpa.repository.JpaSpecificationExecutor<LookupValue> {

    @org.springframework.data.jpa.repository.Query(value = "SELECT EXISTS(SELECT 1 FROM lookup_values WHERE lookup_type=:type AND code=:code)", nativeQuery = true)
    boolean identifierExists(String type, String code);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select v from LookupValue v where v.id=:id")
    java.util.Optional<LookupValue> findForUpdate(Long id);

    List<LookupValue> findByTypeAndCodeIn(String type, Collection<String> codes);

    // Serialize new selections with retirement across API instances.
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_READ)
    @org.springframework.data.jpa.repository.Query("select v from LookupValue v where v.type=:type and v.code in :codes order by v.id")
    List<LookupValue> findForSelection(String type, Collection<String> codes);

    @org.springframework.data.jpa.repository.Query("select v from LookupValue v where v.type=:type and v.active=true order by v.displayOrder, v.name, v.id")
    List<LookupValue> findByTypeAndActiveTrueOrderByDisplayOrderAscNameAsc(String type);

    List<LookupValue> findByTypeAndCodeInAndActiveTrue(String type, Collection<String> codes);
}
