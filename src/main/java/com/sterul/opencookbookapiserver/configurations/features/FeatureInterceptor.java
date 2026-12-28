package com.sterul.opencookbookapiserver.configurations.features;

import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import com.sterul.opencookbookapiserver.configurations.HandlerAnnotations;
import com.sterul.opencookbookapiserver.services.SignedInUserService;
import com.sterul.opencookbookapiserver.services.exceptions.ElementNotFound;
import com.sterul.opencookbookapiserver.services.features.FeatureService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Hides what an endpoint declares with {@link RequiresFeature} from everybody without the feature. */
public class FeatureInterceptor implements HandlerInterceptor {

    private final FeatureService features;
    private final SignedInUserService signedInUser;

    public FeatureInterceptor(FeatureService features, SignedInUserService signedInUser) {
        this.features = features;
        this.signedInUser = signedInUser;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        var required = handler instanceof HandlerMethod method
                ? HandlerAnnotations.onMethodOrController(method, RequiresFeature.class)
                : null;
        if (required != null && !features.has(signedInUser.get(), required.value())) {
            throw new ElementNotFound();
        }
        return true;
    }
}
