package com.sterul.opencookbookapiserver.services.instance;

import java.time.Clock;
import java.time.Duration;
import java.util.List;

import org.springframework.stereotype.Service;

import com.sterul.opencookbookapiserver.repositories.RefreshTokenRepository;

/** Which API levels the apps in use speak, to see how long apps stay outdated. */
@Service
public class ApiLevelInsights {

    private final RefreshTokenRepository tokens;
    private final Clock clock;

    public ApiLevelInsights(RefreshTokenRepository tokens, Clock clock) {
        this.tokens = tokens;
        this.clock = clock;
    }

    public record LevelInUse(Integer level, long signIns) {
    }

    /** Sign ins used within the last {@code days} days, by the level their app sent last, newest level first. */
    public List<LevelInUse> levelsInUse(int days) {
        return tokens.countSignInsByApiLevel(clock.instant().minus(Duration.ofDays(days))).stream()
                .map(count -> new LevelInUse(count.getLevel(), count.getSignIns()))
                .toList();
    }
}
