package com.sterul.opencookbookapiserver.integration;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

/** Changes to a shopping list as the app sends them. */
final class ShoppingOps {

    private ShoppingOps() {
    }

    record Op(String opId, String type, String itemId, String name, String spec, String aisle, Boolean prioritized,
            String mealId, Instant at, boolean fromSuggestion) {

        Op(String opId, String type, String itemId, String name, String spec, String aisle, Boolean prioritized,
                String mealId, Instant at) {
            this(opId, type, itemId, name, spec, aisle, prioritized, mealId, at, false);
        }

        Op(String opId, String type, String itemId, String name, String spec, String aisle, Boolean prioritized,
                String mealId) {
            this(opId, type, itemId, name, spec, aisle, prioritized, mealId, Instant.now());
        }

        Op at(Instant when) {
            return new Op(opId, type, itemId, name, spec, aisle, prioritized, mealId, when, fromSuggestion);
        }

        Op fromASuggestion() {
            return new Op(opId, type, itemId, name, spec, aisle, prioritized, mealId, at, true);
        }

        String json() {
            return "{\"opId\":\"%s\",\"type\":\"%s\",\"itemId\":\"%s\",\"at\":\"%s\"%s%s%s%s%s%s}".formatted(opId, type,
                    itemId, at, field("name", name), field("spec", spec), field("aisle", aisle),
                    prioritized == null ? "" : ",\"prioritized\":" + prioritized, field("mealId", mealId),
                    fromSuggestion ? ",\"fromSuggestion\":true" : "");
        }

        private static String field(String key, String value) {
            return value == null ? "" : ",\"" + key + "\":\"" + value + "\"";
        }
    }

    static Op add(String name, String spec) {
        return add(UUID.randomUUID().toString(), name, spec);
    }

    static Op add(String itemId, String name, String spec) {
        return new Op(UUID.randomUUID().toString(), "ADD", itemId, name, spec, null, null, null);
    }

    static Op prioritize(String itemId, boolean prioritized) {
        return new Op(UUID.randomUUID().toString(), "UPDATE", itemId, null, null, null, prioritized, null);
    }

    static Op op(String type, String itemId) {
        return new Op(UUID.randomUUID().toString(), type, itemId, null, null, null, null, null);
    }

    static Op removeMeal(String itemId, String mealId) {
        return new Op(UUID.randomUUID().toString(), "REMOVE_MEAL", itemId, null, null, null, null, mealId);
    }

    static void apply(MockMvc mockMvc, String emailAddress, long list, Op... ops) throws Exception {
        mockMvc.perform(post("/api/v1/shopping/lists/" + list + "/ops").param("since", "0").with(user(emailAddress))
                        .contentType(MediaType.APPLICATION_JSON).content(body(List.of(ops))))
                .andExpect(status().isOk());
    }

    /** Milk from a suggestion, added a while ago (so buying it is no slip) and bought; bread typed and still listed. */
    static long shopMilkAndBread(MockMvc mockMvc, String emailAddress) throws Exception {
        var list = ownList(mockMvc, emailAddress);
        var milk = UUID.randomUUID().toString();
        var earlier = Instant.now().minus(10, ChronoUnit.MINUTES);
        apply(mockMvc, emailAddress, list, add(milk, "Milch", null).at(earlier).fromASuggestion(),
                add("Brot", null).at(earlier), op("BUY", milk));
        return list;
    }

    static String body(List<Op> ops) {
        return "{\"ops\":[" + String.join(",", ops.stream().map(Op::json).toList()) + "]}";
    }

    static long ownList(MockMvc mockMvc, String emailAddress) throws Exception {
        return listOf(mockMvc, emailAddress, "$[?(@.householdId == null)].id");
    }

    static long householdList(MockMvc mockMvc, String emailAddress) throws Exception {
        return listOf(mockMvc, emailAddress, "$[?(@.householdId != null)].id");
    }

    private static long listOf(MockMvc mockMvc, String emailAddress, String path) throws Exception {
        var lists = mockMvc.perform(get("/api/v1/shopping/lists").with(user(emailAddress)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Number> ids = JsonPath.read(lists, path);
        return ids.get(0).longValue();
    }
}
