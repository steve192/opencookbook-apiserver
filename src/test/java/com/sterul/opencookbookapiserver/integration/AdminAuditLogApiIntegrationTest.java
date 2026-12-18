package com.sterul.opencookbookapiserver.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.entities.audit.AuditCredential;
import com.sterul.opencookbookapiserver.entities.audit.AuditLogEntry;
import com.sterul.opencookbookapiserver.entities.audit.AuditOutcome;
import com.sterul.opencookbookapiserver.entities.audit.AuditTarget;
import com.sterul.opencookbookapiserver.repositories.AuditLogRepository;
import com.sterul.opencookbookapiserver.repositories.UserRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("integration-test")
class AdminAuditLogApiIntegrationTest extends IntegrationTestBase {

    private static final String OPERATOR = "audit-admin-operator@example.com";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private AuditLogRepository auditLog;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private Clock clock;

    private CookpalUser anna;

    @BeforeEach
    void setUp() {
        auditLog.deleteAll();
        anna = TestAccounts.recreate(userRepository, "audit-admin-" + UUID.randomUUID() + "@example.com", "unused");
        // Noon yesterday, so the recent entries share one day of the statistics whatever the time of the run.
        var noon = LocalDate.now(clock).minusDays(1).atTime(LocalTime.NOON).atZone(clock.getZone()).toInstant();
        auditLog.saveAll(List.of(
                entry(noon.minus(3, ChronoUnit.HOURS), AuditAction.RECIPE_CREATED, AuditOutcome.SUCCEEDED, 200, null,
                        "11"),
                entry(noon.minus(2, ChronoUnit.HOURS), AuditAction.RECIPE_UPDATED, AuditOutcome.REFUSED, 404,
                        "RESOURCE_NOT_FOUND", "12"),
                entry(noon.minus(1, ChronoUnit.HOURS), AuditAction.RECIPE_UPDATED, AuditOutcome.FAILED, 500,
                        "INTERNAL_ERROR", "11"),
                entry(noon.minus(40, ChronoUnit.DAYS), AuditAction.RECIPE_DELETED, AuditOutcome.SUCCEEDED, 204, null,
                        "13")));
    }

    @Test
    void anOperatorPagesThroughTheNewestEntriesFirstWithWhoMadeThem() throws Exception {
        mockMvc.perform(get("/api/v1/admin/audit-log").param("size", "2").with(operator()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(4))
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].outcome").value("FAILED"))
                .andExpect(jsonPath("$.content[0].emailAddress").value(anna.getEmailAddress()))
                .andExpect(jsonPath("$.content[0].targetType").value("RECIPE"))
                .andExpect(jsonPath("$.content[0].details.LINES").value(3))
                .andExpect(jsonPath("$.content[1].outcome").value("REFUSED"));
    }

    @Test
    void everyFilterGivenNarrowsTheEntries() throws Exception {
        mockMvc.perform(get("/api/v1/admin/audit-log").with(operator())
                        .param("action", "RECIPE_UPDATED").param("userId", String.valueOf(anna.getUserId()))
                        .param("q", "11"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].reason").value("INTERNAL_ERROR"));
    }

    @Test
    void aFilterOfSeveralValuesMatchesAnyOfThem() throws Exception {
        mockMvc.perform(get("/api/v1/admin/audit-log").with(operator()).param("outcome", "REFUSED,FAILED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(2));
    }

    @Test
    void entriesSortByAnAllowedColumn() throws Exception {
        mockMvc.perform(get("/api/v1/admin/audit-log").param("sort", "status,asc").with(operator()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].status").value(200));
    }

    @Test
    void sortingByAnythingElseIsRefused() throws Exception {
        mockMvc.perform(get("/api/v1/admin/audit-log").param("sort", "user.password").with(operator()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void theStatisticsCountOnlyTheRecentPeriod() throws Exception {
        mockMvc.perform(get("/api/v1/admin/audit-log/statistics").with(operator()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.peopleLast30Days").value(1))
                .andExpect(jsonPath("$.changes").value(3))
                .andExpect(jsonPath("$.refused").value(1))
                .andExpect(jsonPath("$.failed").value(1))
                .andExpect(jsonPath("$.changesPerDay[*].count").value(Matchers.contains(3)))
                .andExpect(jsonPath("$.actions[0].key").value("RECIPE_UPDATED"))
                .andExpect(jsonPath("$.actions[0].count").value(2))
                .andExpect(jsonPath("$.failingActions[0].key").value("RECIPE_UPDATED"))
                .andExpect(jsonPath("$.failingActions[0].count").value(1));
    }

    @Test
    void readingTheLogIsNotRecordedInIt() throws Exception {
        mockMvc.perform(get("/api/v1/admin/audit-log").with(operator())).andExpect(status().isOk());

        assertThat(auditLog.count()).isEqualTo(4);
    }

    @Test
    void anOrdinaryUserCannotReadTheLog() throws Exception {
        mockMvc.perform(get("/api/v1/admin/audit-log").with(user(anna.getEmailAddress())))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/audit-log/statistics").with(user(anna.getEmailAddress())))
                .andExpect(status().isForbidden());
    }

    private AuditLogEntry entry(Instant at, AuditAction action, AuditOutcome outcome, int status, String reason,
            String recipeId) {
        return AuditLogEntry.builder().at(at).user(anna).action(action).outcome(outcome).status(status).reason(reason)
                .credential(AuditCredential.SESSION).targetType(AuditTarget.RECIPE).targetId(recipeId)
                .details(Map.of("LINES", 3)).build();
    }

    private static RequestPostProcessor operator() {
        return TestAccounts.operator(OPERATOR);
    }
}
