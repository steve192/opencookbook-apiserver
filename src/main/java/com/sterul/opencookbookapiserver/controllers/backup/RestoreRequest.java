package com.sterul.opencookbookapiserver.controllers.backup;

/** @param password left out for a backup that is not encrypted */
public record RestoreRequest(String password) {
}
