package com.sterul.opencookbookapiserver.services.instance;

import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.web.accept.ApiVersionStrategy;
import org.springframework.web.accept.SemanticApiVersionParser.Version;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** The level the current request's app sent, unlike Spring's {@link Version} without the default. */
@Component
public class SentApiLevel {

    private final ApiVersionStrategy versions;

    public SentApiLevel(ApiVersionStrategy versions) {
        this.versions = versions;
    }

    /** @return empty when the app sent none, or outside a request */
    public Optional<Integer> ofCurrentRequest() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) {
            return Optional.empty();
        }
        return Optional.ofNullable(versions.resolveVersion(attributes.getRequest()))
                .map(sent -> ((Version) versions.parseVersion(sent)).getMajor());
    }
}
