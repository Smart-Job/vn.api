package org.backend.support.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import java.lang.annotation.*;

/** No support beans/routes or database access until explicitly enabled after schema setup. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@ConditionalOnProperty(prefix = "support", name = "enabled", havingValue = "true", matchIfMissing = false)
public @interface SupportEnabled { }
