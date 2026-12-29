package com.wintercogs.beyonddimensions.integration;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface BDIntegrationModule
{
    String modId();

    /**
     * modid of other integration modules this module depends on (for example, a bridge depends on two primary integrations).
     * If any dependency is absent or disabled by a startup switch, this module also skips loading.
     */
    String[] requires() default {};
}
