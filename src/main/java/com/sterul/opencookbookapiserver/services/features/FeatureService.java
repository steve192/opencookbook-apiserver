package com.sterul.opencookbookapiserver.services.features;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.features.Feature;
import com.sterul.opencookbookapiserver.entities.features.FeatureAudience;
import com.sterul.opencookbookapiserver.entities.features.FeatureRelease;
import com.sterul.opencookbookapiserver.entities.features.FeatureTester;
import com.sterul.opencookbookapiserver.repositories.FeatureReleaseRepository;
import com.sterul.opencookbookapiserver.repositories.FeatureTesterRepository;
import com.sterul.opencookbookapiserver.repositories.UserRepository;
import com.sterul.opencookbookapiserver.services.exceptions.ElementNotFound;

import lombok.extern.slf4j.Slf4j;

/** Who has which feature. Everything of an unfinished feature asks here, so nobody else notices it. */
@Service
@Transactional
@Slf4j
public class FeatureService {

    private final FeatureReleaseRepository releases;
    private final FeatureTesterRepository testers;
    private final UserRepository users;
    private final Clock clock;

    public FeatureService(FeatureReleaseRepository releases, FeatureTesterRepository testers, UserRepository users,
            Clock clock) {
        this.releases = releases;
        this.testers = testers;
        this.users = users;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public boolean has(CookpalUser user, Feature feature) {
        return switch (audienceOf(feature)) {
            case NOBODY -> false;
            case SELECTED -> testers.existsById(new FeatureTester.Key(feature, user.getUserId()));
            case EVERYBODY -> true;
        };
    }

    @Transactional(readOnly = true)
    public List<Feature> of(CookpalUser user) {
        return Stream.of(Feature.values()).filter(feature -> has(user, feature)).toList();
    }

    @Transactional(readOnly = true)
    public FeatureAudience audienceOf(Feature feature) {
        return releases.findById(feature).map(FeatureRelease::getAudience).orElse(FeatureAudience.NOBODY);
    }

    public record Tester(CookpalUser account, Instant since) {
    }

    @Transactional(readOnly = true)
    public List<Tester> testersOf(Feature feature) {
        return testers.findAllOf(feature).stream()
                .map(tester -> new Tester(tester.getAccount(), tester.getSince())).toList();
    }

    /** How many accounts turned the feature on for themselves. */
    @Transactional(readOnly = true)
    public long countTurnedOn(Feature feature) {
        return switch (feature) {
            case FOOD_DIARY -> users.countByFoodDiaryTrue();
        };
    }

    public void setAudience(Feature feature, FeatureAudience audience) {
        log.info("Feature {} is now for {}", feature, audience);
        releases.save(new FeatureRelease(feature, audience));
    }

    /** Choosing somebody again keeps the day they were chosen first. */
    public void addTester(Feature feature, Long userId) {
        if (!users.existsById(userId)) {
            throw new ElementNotFound();
        }
        if (!testers.existsById(new FeatureTester.Key(feature, userId))) {
            testers.save(new FeatureTester(feature, userId, clock.instant()));
        }
    }

    /** Hides the feature from them; what they stored with it stays. */
    public void removeTester(Feature feature, Long userId) {
        testers.deleteById(new FeatureTester.Key(feature, userId));
    }
}
