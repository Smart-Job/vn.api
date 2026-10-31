package org.backend.support;

import org.backend.support.controller.SupportStreamController;
import org.backend.support.realtime.*;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class SupportRealtimeDisabledTest {
    private final ApplicationContextRunner context = new ApplicationContextRunner().withUserConfiguration(
            SupportRealtimeProperties.class, SupportStreamAuthorization.class, SupportStreamBroker.class,
            SupportRealtimeRedisConfiguration.class, SupportStreamController.class);

    @Test void realtimeFlagAloneDoesNotEnableSupportOrRequireDependencies() {
        context.withPropertyValues("support.realtime.enabled=true").run(c -> {
            assertNull(c.getStartupFailure()); assertTrue(c.getBeansOfType(SupportStreamBroker.class).isEmpty());
            assertTrue(c.getBeansOfType(SupportStreamController.class).isEmpty());
        });
    }
    @Test void restSupportAloneDoesNotStartStreamThreadsOrRoutes() {
        context.withPropertyValues("support.enabled=true").run(c -> {
            assertNull(c.getStartupFailure()); assertTrue(c.getBeansOfType(SupportRealtimeProperties.class).isEmpty());
            assertTrue(c.getBeansOfType(SupportStreamAuthorization.class).isEmpty());
        });
    }
    @Test void broadOriginsAndUnboundedDeliverySettingsAreRejected() {
        var settings = new SupportRealtimeProperties();
        settings.setAllowedOrigins(List.of("*")); assertThrows(IllegalArgumentException.class,settings::validate);
        settings.setAllowedOrigins(List.of("https://admin.example.invalid/path")); assertThrows(IllegalArgumentException.class,settings::validate);
        settings.setAllowedOrigins(List.of("https://admin.example.invalid")); settings.validate();
        settings.setMaxConnections(100_000); assertThrows(IllegalArgumentException.class,settings::validate);
    }

    @Test void RedisFanoutNeedsExplicitOptInAndAValidChannel() {
        var settings=new SupportRealtimeProperties();
        settings.setRedisFanoutEnabled(true);settings.setRedisChannel("bad channel");
        assertThrows(IllegalArgumentException.class,settings::validate);
        settings.setRedisChannel("smartjob:support:realtime");settings.validate();
    }
}
