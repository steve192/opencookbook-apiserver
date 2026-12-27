package com.sterul.opencookbookapiserver.controllers;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.sterul.opencookbookapiserver.ratelimiting.RateLimitTier;
import com.sterul.opencookbookapiserver.ratelimiting.RateLimited;
import com.sterul.opencookbookapiserver.services.voice.VoiceModelStore;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/v1/voice-models")
@Tag(name = "Voice models", description = "What the app needs to understand spoken commands")
public class VoiceModelController {

    private final VoiceModelStore voiceModels;

    public VoiceModelController(VoiceModelStore voiceModels) {
        this.voiceModels = voiceModels;
    }

    @Operation(summary = "Download a language's voice model", description = "A zip archive of about 45 MB.")
    @RateLimited(RateLimitTier.EXPENSIVE)
    @GetMapping("/{language}")
    public ResponseEntity<Resource> download(@PathVariable String language) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/zip"))
                .body(new FileSystemResource(voiceModels.archive(language)));
    }
}
