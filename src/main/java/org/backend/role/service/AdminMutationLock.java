package org.backend.role.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** One database mutex shared by all Admin role/account writes, across API instances. */
@Component
public class AdminMutationLock {
    @PersistenceContext
    private EntityManager entityManager;

    @Transactional(propagation = Propagation.MANDATORY)
    public void acquire() {
        entityManager.createNativeQuery("SELECT lock_name FROM admin_security_guard WHERE lock_name = 'ADMIN_RBAC' FOR UPDATE")
                .getSingleResult();
        // Refresh state loaded before waiting (e.g. by authentication). Call this before any entity changes.
        entityManager.clear();
    }
}
