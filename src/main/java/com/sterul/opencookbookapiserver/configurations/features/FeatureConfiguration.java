package com.sterul.opencookbookapiserver.configurations.features;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.sterul.opencookbookapiserver.services.SignedInUserService;
import com.sterul.opencookbookapiserver.services.features.FeatureService;

/** One interceptor for every endpoint; only those annotated with {@code @RequiresFeature} are hidden. */
@Configuration
public class FeatureConfiguration implements WebMvcConfigurer {

    private final FeatureInterceptor interceptor;

    public FeatureConfiguration(FeatureService features, SignedInUserService signedInUser) {
        this.interceptor = new FeatureInterceptor(features, signedInUser);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(interceptor);
    }
}
