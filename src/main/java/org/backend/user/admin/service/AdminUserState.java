package org.backend.user.admin.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.backend.user.entity.User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Locks and refreshes the existing account row; it stores no Admin revision state. */
@Service
public class AdminUserState {
    private final EntityManager entityManager;

    public AdminUserState(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void lock(User account) {
        // Refresh even when the current actor/target is already in the persistence context.
        entityManager.refresh(account, LockModeType.PESSIMISTIC_WRITE);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void refreshAfterWrite(User account) {
        entityManager.flush();
        entityManager.refresh(account);
    }
}
