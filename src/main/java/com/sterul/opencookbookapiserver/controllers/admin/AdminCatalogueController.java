package com.sterul.opencookbookapiserver.controllers.admin;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.sterul.opencookbookapiserver.controllers.admin.requests.AdminCustomFoodRequest;
import com.sterul.opencookbookapiserver.controllers.admin.responses.AdminCatalogueFoodResponse;
import com.sterul.opencookbookapiserver.controllers.admin.responses.AdminCatalogueFoodSummary;
import com.sterul.opencookbookapiserver.controllers.admin.responses.AdminCatalogueDatasetResponse;
import com.sterul.opencookbookapiserver.entities.catalogue.CatalogueFood;
import com.sterul.opencookbookapiserver.entities.recipe.Diet;
import com.sterul.opencookbookapiserver.services.audit.AuditContext;
import com.sterul.opencookbookapiserver.services.catalogue.CatalogueService;
import com.sterul.opencookbookapiserver.services.catalogue.dataset.CatalogueDatasetReader;
import com.sterul.opencookbookapiserver.configurations.audit.Audited;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@RestController
@RequestMapping(AdminPaths.BASE + "/catalogue")
@Tag(name = "Nutrition catalogue", description = "Foods ingredients link to for their nutrients")
public class AdminCatalogueController {

    private final CatalogueService catalogueService;
    private final CatalogueDatasetReader datasetReader;
    private final AuditContext audit;

    public AdminCatalogueController(CatalogueService catalogueService, CatalogueDatasetReader datasetReader,
            AuditContext audit) {
        this.audit = audit;
        this.catalogueService = catalogueService;
        this.datasetReader = datasetReader;
    }

    public record NameRequest(@NotBlank String languageIsoCode, @NotBlank String name) {
    }

    public record MergeRequest(@NotNull Long targetId) {
    }

    /** @param dietClass null puts the food back to unclassified */
    public record DietClassRequest(Diet dietClass) {
    }

    @Operation(summary = "Every catalogue food, as list rows")
    @GetMapping("/foods")
    public List<AdminCatalogueFoodSummary> getFoods() {
        return catalogueService.getAllFoods().stream().map(AdminCatalogueFoodSummary::fromEntity).toList();
    }

    @Operation(summary = "One catalogue food")
    @GetMapping("/foods/{id}")
    public AdminCatalogueFoodResponse getFood(@PathVariable Long id) {
        return response(catalogueService.getFood(id));
    }

    @Operation(summary = "Add a custom food")
    @Audited(AuditAction.ADMIN_FOOD_CREATED)
    @PostMapping("/foods")
    public AdminCatalogueFoodResponse createFood(@Valid @RequestBody AdminCustomFoodRequest request) {
        var created = catalogueService.createCustomFood(request.toCustomFood());
        audit.target(created.getId());
        return response(created);
    }

    @Operation(summary = "Correct a custom food", description = "Foods shipped with the dataset are read-only.")
    @Audited(AuditAction.ADMIN_FOOD_UPDATED)
    @PutMapping("/foods/{id}")
    public AdminCatalogueFoodResponse updateFood(@PathVariable Long id, @Valid @RequestBody AdminCustomFoodRequest request) {
        return response(catalogueService.updateCustomFood(id, request.toCustomFood()));
    }

    @Operation(summary = "Delete a custom food", description = "Only while no ingredient links to it and no food is its variant.")
    @Audited(AuditAction.ADMIN_FOOD_DELETED)
    @DeleteMapping("/foods/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteFood(@PathVariable Long id) {
        catalogueService.deleteCustomFood(id);
    }

    @Operation(summary = "Add a name to a food", description = "Also for dataset foods; the name must not belong to another food.")
    @Audited(AuditAction.ADMIN_FOOD_NAME_ADDED)
    @PostMapping("/foods/{id}/names")
    public AdminCatalogueFoodResponse addName(@PathVariable Long id, @Valid @RequestBody NameRequest request) {
        return response(catalogueService.addName(id, request.languageIsoCode(), request.name()));
    }

    @Operation(summary = "Remove a name an administrator added")
    @Audited(AuditAction.ADMIN_FOOD_NAME_REMOVED)
    @DeleteMapping("/foods/{id}/names")
    public AdminCatalogueFoodResponse removeName(@PathVariable Long id, @RequestParam String languageIsoCode,
            @RequestParam String name) {
        return response(catalogueService.removeName(id, languageIsoCode, name));
    }

    @Operation(summary = "Correct what a food counts as for a diet",
            description = "Allowed for dataset foods too: the shipped class is read from a description, and the "
                    + "correction is marked as an administrator's so later dataset releases keep it.")
    @Audited(AuditAction.ADMIN_FOOD_DIET_CLASS_SET)
    @PutMapping("/foods/{id}/diet-class")
    public AdminCatalogueFoodResponse classify(@PathVariable Long id, @Valid @RequestBody DietClassRequest request) {
        return response(catalogueService.classifyByAdmin(id, request.dietClass()));
    }

    @Operation(summary = "Merge a custom food into another food",
            description = "Ingredients linked to the custom food move to the target, its names too; the custom food is deleted.")
    @Audited(AuditAction.ADMIN_FOOD_MERGED)
    @PostMapping("/foods/{id}/merge")
    public AdminCatalogueFoodResponse merge(@PathVariable Long id, @Valid @RequestBody MergeRequest request) {
        return response(catalogueService.mergeCustomFood(id, request.targetId()));
    }

    @Operation(summary = "The shipped dataset and its imports into this instance")
    @GetMapping("/dataset")
    public AdminCatalogueDatasetResponse getDataset() {
        return AdminCatalogueDatasetResponse.of(datasetReader.manifest(), catalogueService.getImports());
    }

    private AdminCatalogueFoodResponse response(CatalogueFood food) {
        return AdminCatalogueFoodResponse.fromEntity(food, catalogueService.countLinkedIngredients(food));
    }
}
