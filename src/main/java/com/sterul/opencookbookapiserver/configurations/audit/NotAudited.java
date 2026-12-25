package com.sterul.opencookbookapiserver.configurations.audit;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * A POST that only reads (it takes a body a GET cannot carry), a piece of an upload whose completion is audited, or the
 * token refresh, which the app sends every few minutes and would bury every real change.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface NotAudited {
}
