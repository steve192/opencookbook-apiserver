package com.sterul.opencookbookapiserver.controllers.diary;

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

import com.sterul.opencookbookapiserver.configurations.audit.Audited;
import com.sterul.opencookbookapiserver.controllers.diary.requests.DiaryFoodRequest;
import com.sterul.opencookbookapiserver.controllers.diary.responses.DiaryFoodResponse;
import com.sterul.opencookbookapiserver.controllers.diary.responses.DiaryFoodSearchResponse;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.entities.diary.DiaryFood;
import com.sterul.opencookbookapiserver.services.SignedInUserService;
import com.sterul.opencookbookapiserver.services.audit.AuditContext;
import com.sterul.opencookbookapiserver.services.catalogue.linking.CatalogueSearchService;
import com.sterul.opencookbookapiserver.services.diary.Barcode;
import com.sterul.opencookbookapiserver.services.diary.DiaryFoodService;
import com.sterul.opencookbookapiserver.services.exceptions.ElementNotFound;
import com.sterul.opencookbookapiserver.services.languages.UserLanguages;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping(DiaryPaths.BASE + "/foods")
@Tag(name = "Food diary")
public class DiaryFoodController extends DiaryControllerBase {

    private static final int MOST_PLAIN_FOODS = 25;
    private static final int MOST_PRODUCTS = 25;

    private final DiaryFoodService foods;
    private final CatalogueSearchService catalogue;
    private final UserLanguages languages;
    private final AuditContext audit;

    public DiaryFoodController(DiaryFoodService foods, CatalogueSearchService catalogue, UserLanguages languages,
            AuditContext audit, SignedInUserService signedInUser) {
        super(signedInUser);
        this.foods = foods;
        this.catalogue = catalogue;
        this.languages = languages;
        this.audit = audit;
    }

    @Operation(summary = "Search plain foods and products", description = "Recipes are searched in the app.")
    @GetMapping
    public DiaryFoodSearchResponse search(@RequestParam @NotBlank @Size(max = 120) String query) {
        var user = getDiaryKeeper();
        var language = languages.forUser(user).getLanguage();
        return new DiaryFoodSearchResponse(
                catalogue.search(query, language, MOST_PLAIN_FOODS).stream()
                        .map(found -> DiaryFoodResponse.of(found.food(), language)).toList(),
                foods.search(query, MOST_PRODUCTS, user).stream().map(food -> DiaryFoodResponse.of(food, user)).toList());
    }

    @Operation(summary = "The products and foods you entered")
    @GetMapping("/mine")
    public List<DiaryFoodResponse> getMine() {
        var user = getDiaryKeeper();
        return foods.enteredBy(user).stream().map(food -> DiaryFoodResponse.of(food, user)).toList();
    }

    @Operation(summary = "What a scanned barcode is",
            description = "Your own entry, else your household's, else the one shared with everybody. RESOURCE_NOT_FOUND "
                    + "for one nobody told you about, even if others entered it.")
    @GetMapping("/barcode/{barcode}")
    public DiaryFoodResponse getByBarcode(@PathVariable String barcode) {
        var user = getDiaryKeeper();
        return foods.findByBarcode(Barcode.gtin(barcode), user).map(food -> DiaryFoodResponse.of(food, user))
                .orElseThrow(ElementNotFound::new);
    }

    @Operation(summary = "Say what a barcode is",
            description = "Seen by you and your household, and by everybody once enough households entered the same.")
    @Audited(AuditAction.DIARY_PRODUCT_SAVED)
    @PutMapping("/barcode/{barcode}")
    public DiaryFoodResponse saveProduct(@PathVariable String barcode, @Valid @RequestBody DiaryFoodRequest request) {
        var user = getDiaryKeeper();
        return saved(foods.enterProduct(Barcode.gtin(barcode), request.toDescription(), user), user);
    }

    @Operation(summary = "Add a food of your own without a barcode")
    @Audited(AuditAction.DIARY_FOOD_ADDED)
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DiaryFoodResponse add(@Valid @RequestBody DiaryFoodRequest request) {
        var user = getDiaryKeeper();
        return saved(foods.add(request.toDescription(), user), user);
    }

    @Operation(summary = "Change a product or food you entered")
    @Audited(AuditAction.DIARY_FOOD_UPDATED)
    @PutMapping("/{id}")
    public DiaryFoodResponse update(@PathVariable Long id, @Valid @RequestBody DiaryFoodRequest request) {
        var user = getDiaryKeeper();
        return saved(foods.update(id, request.toDescription(), user), user);
    }

    @Operation(summary = "Delete a product or food you entered", description = "Diary entries of it stay.")
    @Audited(AuditAction.DIARY_FOOD_DELETED)
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        foods.delete(id, getDiaryKeeper());
    }

    private DiaryFoodResponse saved(DiaryFood food, CookpalUser user) {
        audit.target(food.getId());
        return DiaryFoodResponse.of(food, user);
    }
}
