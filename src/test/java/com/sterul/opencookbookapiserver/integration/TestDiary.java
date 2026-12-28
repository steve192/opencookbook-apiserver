package com.sterul.opencookbookapiserver.integration;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.sterul.opencookbookapiserver.entities.features.Feature;
import com.sterul.opencookbookapiserver.entities.features.FeatureAudience;
import com.sterul.opencookbookapiserver.entities.features.FeatureRelease;
import com.sterul.opencookbookapiserver.repositories.FeatureReleaseRepository;
import com.sterul.opencookbookapiserver.repositories.UserRepository;

/** People who keep a food diary, and entries as the app sends them. */
final class TestDiary {

    static final String BASE = "/api/v1/diary";

    private TestDiary() {
    }

    static void releaseToEverybody(FeatureReleaseRepository releases) {
        releases.save(new FeatureRelease(Feature.FOOD_DIARY, FeatureAudience.EVERYBODY));
    }

    /** @return the address of a new account that agreed to a diary */
    static String keeper(UserRepository users, String name) {
        var user = TestAccounts.ensure(users, name + "-" + UUID.randomUUID() + "@example.com");
        user.setFoodDiary(true);
        return users.save(user).getEmailAddress();
    }

    static String entry(String day, String name, float kcal, String... more) {
        var fields = new ArrayList<>(List.of("\"day\":\"" + day + "\"", "\"meal\":\"LUNCH\"", "\"name\":\"" + name + "\"",
                "\"nutrients\":{\"energyKcal\":" + kcal + ",\"fibre\":2}"));
        fields.addAll(List.of(more));
        return "{" + String.join(",", fields) + "}";
    }

    static ResultActions send(MockMvc mockMvc, String keeper, MockHttpServletRequestBuilder request, String body)
            throws Exception {
        return mockMvc.perform(request.with(user(keeper)).contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
