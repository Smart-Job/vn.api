package org.backend.support.realtime;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import java.lang.annotation.*;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@ConditionalOnProperty(prefix = "support", name = {"enabled", "realtime.enabled"}, havingValue = "true", matchIfMissing = false)
public @interface SupportRealtimeEnabled { }
