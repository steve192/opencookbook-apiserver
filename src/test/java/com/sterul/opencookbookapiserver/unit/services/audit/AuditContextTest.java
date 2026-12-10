package com.sterul.opencookbookapiserver.unit.services.audit;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.sterul.opencookbookapiserver.services.RecipeImportService;
import com.sterul.opencookbookapiserver.services.audit.AuditContext;
import com.sterul.opencookbookapiserver.services.audit.AuditDetail;

class AuditContextTest {

    private final AuditContext context = new AuditContext();
    private final MockHttpServletRequest request = new MockHttpServletRequest();

    @BeforeEach
    void startRequest() {
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @AfterEach
    void endRequest() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void aDetailKeepsItsOwnKindOfValue() {
        context.put(AuditDetail.INPUT, RecipeImportService.Input.LINK);
        context.put(AuditDetail.HOST, "www.chefkoch.de");
        context.put(AuditDetail.IMPORTER, "ChefkochImporter");
        context.put(AuditDetail.SAVED, true);
        context.count(AuditDetail.ITEMS_ADDED);
        context.count(AuditDetail.ITEMS_ADDED);

        assertThat(details()).containsExactlyInAnyOrderEntriesOf(Map.of(
                "INPUT", "LINK", "HOST", "www.chefkoch.de", "IMPORTER", "ChefkochImporter", "SAVED", true,
                "ITEMS_ADDED", 2L));
    }

    @Test
    void textAPersonWroteIsLeftOut() {
        context.put(AuditDetail.HOST, "Omas beste Lasagne");
        context.put(AuditDetail.IMPORTER, "two words");
        context.put(AuditDetail.SAVED, "yes");
        context.put(AuditDetail.INPUT, "LINK");
        context.put(AuditDetail.ITEMS_ADDED, -1);
        context.count(AuditDetail.HOST);

        assertThat(details()).isEmpty();
    }

    @Test
    void outsideARequestNothingIsKept() {
        RequestContextHolder.resetRequestAttributes();

        context.put(AuditDetail.SAVED, true);

        assertThat(details()).isEmpty();
    }

    private Map<String, Object> details() {
        return context.factsOf(request).getDetails();
    }
}
