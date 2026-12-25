package com.sterul.opencookbookapiserver.controllers.admin.requests;

/** @param password left out for a backup that is not encrypted */
public record AdminRestoreRequest(String password) {
}
