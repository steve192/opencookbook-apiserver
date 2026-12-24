package com.sterul.opencookbookapiserver.controllers.requests;

import jakarta.validation.constraints.NotBlank;

/** @param language a language tag such as "fr"; one of the instance's languages */
public record LanguageRequest(@NotBlank String language) {
}
