package com.sterul.opencookbookapiserver.repositories;

import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.features.Feature;
import com.sterul.opencookbookapiserver.entities.features.FeatureTester;

public interface FeatureTesterRepository extends JpaRepository<FeatureTester, FeatureTester.Key> {

    /** The longest chosen first. */
    @Query("select tester.since as since, user as account from FeatureTester tester "
            + "join CookpalUser user on user.userId = tester.userId "
            + "where tester.feature = :feature order by tester.since, user.emailAddress")
    List<Tester> findAllOf(Feature feature);

    interface Tester {
        Instant getSince();

        CookpalUser getAccount();
    }
}
