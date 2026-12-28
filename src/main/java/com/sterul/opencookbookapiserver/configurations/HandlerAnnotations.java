package com.sterul.opencookbookapiserver.configurations;

import java.lang.annotation.Annotation;

import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.method.HandlerMethod;

public final class HandlerAnnotations {

    private HandlerAnnotations() {
    }

    /** What the endpoint declares, or else its controller; null when neither does. */
    public static <A extends Annotation> A onMethodOrController(HandlerMethod method, Class<A> annotation) {
        var onMethod = AnnotatedElementUtils.findMergedAnnotation(method.getMethod(), annotation);
        return onMethod != null ? onMethod
                : AnnotatedElementUtils.findMergedAnnotation(method.getBeanType(), annotation);
    }
}
