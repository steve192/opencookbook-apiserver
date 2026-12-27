package com.sterul.opencookbookapiserver.services.voice;

/**
 * What the app needs to understand spoken commands in a language, from its {@code languages/xx/voice-model.json}.
 *
 * @param name   Vosk's name for it
 * @param sha256 of the archive
 */
public record VoiceModel(String name, String sha256) {
}
