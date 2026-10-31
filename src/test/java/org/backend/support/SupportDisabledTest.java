package org.backend.support;

import org.backend.support.controller.*;
import org.backend.support.repository.SupportRepository;
import org.backend.support.security.SupportAccessPolicy;
import org.backend.support.service.SupportService;
import org.backend.support.realtime.SupportChangePublisher;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import static org.junit.jupiter.api.Assertions.*;

class SupportDisabledTest {
    private final ApplicationContextRunner context=new ApplicationContextRunner().withUserConfiguration(
        SupportRequesterController.class,SupportAdminController.class,SupportJsonGuard.class,SupportExceptionAdvice.class,
        SupportService.class,SupportRepository.class,SupportAccessPolicy.class,SupportChangePublisher.class);
    @Test void absentFlagCreatesNoRouteServiceOrSqlBeanEvenWithoutAnyDatabase() {
        context.run(c->{ assertNull(c.getStartupFailure());assertTrue(c.getBeansOfType(SupportService.class).isEmpty());assertTrue(c.getBeansOfType(SupportRepository.class).isEmpty());
            assertTrue(c.getBeansOfType(SupportRequesterController.class).isEmpty());assertTrue(c.getBeansOfType(SupportAdminController.class).isEmpty());
            assertTrue(c.getBeansOfType(SupportJsonGuard.class).isEmpty());assertTrue(c.getBeansOfType(SupportExceptionAdvice.class).isEmpty()); });
    }
    @Test void explicitFalseDoesNotRequireJdbcJwtOrTransactionConfiguration() {
        context.withPropertyValues("support.enabled=false").run(c->{ assertNull(c.getStartupFailure());assertTrue(c.getBeansOfType(SupportAccessPolicy.class).isEmpty()); });
    }
}
