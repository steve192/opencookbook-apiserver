package com.sterul.opencookbookapiserver.services;

import java.util.List;

import jakarta.transaction.Transactional;

import org.springframework.stereotype.Service;
import org.springframework.util.ClassUtils;

import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.recipe.Recipe;
import com.sterul.opencookbookapiserver.services.audit.AuditContext;
import com.sterul.opencookbookapiserver.services.audit.AuditDetail;
import com.sterul.opencookbookapiserver.services.recipeimport.GoogleShareLinkResolver;
import com.sterul.opencookbookapiserver.services.recipeimport.Links;
import com.sterul.opencookbookapiserver.services.recipeimport.RecipeImporterFactory;
import com.sterul.opencookbookapiserver.services.recipeimport.text.RecipeTextImporter;

@Service
@Transactional
public class RecipeImportService {

    private final GoogleShareLinkResolver shareLinks;
    private final RecipeImporterFactory importerFactory;
    private final RecipeTextImporter textImporter;
    private final RecipeService recipeService;
    private final AuditContext audit;

    public RecipeImportService(GoogleShareLinkResolver shareLinks, RecipeImporterFactory importerFactory,
            RecipeTextImporter textImporter, RecipeService recipeService, AuditContext audit) {
        this.shareLinks = shareLinks;
        this.importerFactory = importerFactory;
        this.textImporter = textImporter;
        this.recipeService = recipeService;
        this.audit = audit;
    }

    /** @param saved false for a draft, which has no id until the editor saves it */
    public record ImportedRecipe(Recipe recipe, boolean saved) {
    }

    /** What was imported from, as the audit log records it. */
    public enum Input {
        LINK, TEXT
    }

    /** @param input a link, with at most a title beside it, or a recipe as text */
    public ImportedRecipe importRecipe(String input, CookpalUser owner) {
        var imported = Links.shared(input)
                .map(link -> importLink(link, owner))
                .orElseGet(() -> importText(input, owner));
        audit.put(AuditDetail.SAVED, imported.saved());
        return imported;
    }

    public List<String> getAvailableImportHosts() {
        return importerFactory.getAllImporter();
    }

    private ImportedRecipe importText(String input, CookpalUser owner) {
        audit.put(AuditDetail.INPUT, Input.TEXT);
        return new ImportedRecipe(textImporter.importText(input, owner), false);
    }

    private ImportedRecipe importLink(String link, CookpalUser owner) {
        audit.put(AuditDetail.INPUT, Input.LINK);
        var url = shareLinks.resolve(link);
        audit.put(AuditDetail.HOST, Links.host(url).orElse(null));
        var importer = importerFactory.getRecipeImporter(url);
        audit.put(AuditDetail.IMPORTER, ClassUtils.getUserClass(importer).getSimpleName());
        var recipe = importer.importRecipe(url, owner);
        return importer.needsReview()
                ? new ImportedRecipe(recipe, false)
                : new ImportedRecipe(recipeService.createNewRecipe(recipe), true);
    }
}
