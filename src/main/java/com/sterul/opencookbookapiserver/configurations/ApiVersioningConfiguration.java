package com.sterul.opencookbookapiserver.configurations;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ApiVersionConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.sterul.opencookbookapiserver.services.instance.ApiLevel;

/** The app's API level from its header; see docs/api-compatibility.md. */
@Configuration
public class ApiVersioningConfiguration implements WebMvcConfigurer {

    @Override
    public void configureApiVersioning(ApiVersionConfigurer configurer) {
        configurer.useRequestHeader(ApiLevel.HEADER)
                .setDefaultVersion(ApiLevel.newest().level())
                // Spring refuses unknown levels by default; an app is never turned away, however old or new.
                .setSupportedVersionPredicate(level -> true);
    }
}
