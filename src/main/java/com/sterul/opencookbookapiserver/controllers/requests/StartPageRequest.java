package com.sterul.opencookbookapiserver.controllers.requests;

import com.sterul.opencookbookapiserver.entities.account.StartPage;

import jakarta.validation.constraints.NotNull;

public record StartPageRequest(@NotNull StartPage startPage) {
}
