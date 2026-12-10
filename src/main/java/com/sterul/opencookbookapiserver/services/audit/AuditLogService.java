package com.sterul.opencookbookapiserver.services.audit;

import java.time.Clock;
import java.time.Period;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.entities.audit.AuditLogEntry;
import com.sterul.opencookbookapiserver.entities.audit.AuditTarget;
import com.sterul.opencookbookapiserver.entities.recipe.IngredientEntry;
import com.sterul.opencookbookapiserver.repositories.AuditLogRepository;

/** Writes, keeps and searches the audit log. */
@Service
public class AuditLogService {

    private static final Period KEPT = Period.ofMonths(12);

    private final AuditLogRepository repository;
    private final Clock clock;

    public AuditLogService(AuditLogRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** In a transaction of its own: what it records has already been committed or rolled back. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(AuditLogEntry entry) {
        repository.save(entry);
    }

    @Transactional
    public int deleteExpired() {
        return repository.deleteOlderThan(clock.instant().atZone(clock.getZone()).minus(KEPT).toInstant());
    }

    @Transactional(readOnly = true)
    public Page<AuditLogEntry> search(AuditLogSearch search, Pageable pageable) {
        return repository.findAll(search.toSpecification(), pageable);
    }

    /** By recipe id: how the editor last typed a recipe's ingredients, however long ago; only this log knows. */
    @Transactional(readOnly = true)
    public Map<Long, IngredientEntry> ingredientEntries(Collection<Long> recipeIds) {
        var editorSaves = List.of(AuditAction.RECIPE_CREATED.name(), AuditAction.RECIPE_UPDATED.name());
        return repository.findLatestDetail(AuditTarget.RECIPE.name(),
                        recipeIds.stream().map(String::valueOf).toArray(String[]::new), editorSaves,
                        AuditDetail.INGREDIENT_ENTRY.name()).stream()
                .collect(Collectors.toMap(latest -> Long.valueOf(latest.getKey()),
                        latest -> IngredientEntry.valueOf(latest.getValue())));
    }
}
