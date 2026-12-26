package com.sterul.opencookbookapiserver.integration;

import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Every test class starts its own application on an empty database, so that none sees what another left behind. */
@DirtiesContext
public class IntegrationTestBase {

    @DynamicPropertySource
    static void emptyDatabase(DynamicPropertyRegistry registry) {
        var database = TestDatabase.create();
        registry.add("spring.datasource.url", database::getUrl);
        registry.add("spring.datasource.username", database::getUsername);
        registry.add("spring.datasource.password", database::getPassword);
    }

}
