package com.sterul.opencookbookapiserver.configurations.features;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import com.sterul.opencookbookapiserver.entities.features.Feature;

/** On an endpoint or a whole controller: answers "not found" to whoever does not have the feature. */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RequiresFeature {

    Feature value();
}
