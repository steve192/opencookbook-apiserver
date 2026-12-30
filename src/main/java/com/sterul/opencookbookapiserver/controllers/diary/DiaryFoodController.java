package com.sterul.opencookbookapiserver.controllers.diary;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.accept.SemanticApiVersionParser.Version;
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
import com.sterul.opencookbookapiserver.controllers.diary.requests.DiaryProductRequest;
import com.sterul.opencookbookapiserver.controllers.diary.requests.ProductSizesRequest;
import com.sterul.opencookbookapiserver.controllers.diary.responses.BrandsResponse;
import com.sterul.opencookbookapiserver.controllers.diary.responses.DiaryFoodSearchResponse;
import com.sterul.opencookbookapiserver.controllers.diary.responses.FoodOrProductResponse;
import com.sterul.opencookbookapiserver.controllers.diary.responses.ScannedProductResponse;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.entities.diary.DiaryProduct;
import com.sterul.opencookbookapiserver.services.SignedInUserService;
import com.sterul.opencookbookapiserver.services.audit.AuditContext;
import com.sterul.opencookbookapiserver.services.catalogue.linking.CatalogueSearchService;
import com.sterul.opencookbookapiserver.services.diary.Barcode;
import com.sterul.opencookbookapiserver.services.diary.DiaryEntryService;
import com.sterul.opencookbookapiserver.services.diary.DiaryProductService;
import com.sterul.opencookbookapiserver.services.exceptions.ElementNotFound;
import com.sterul.opencookbookapiserver.services.instance.ApiLevel;
import com.sterul.opencookbookapiserver.services.languages.UserLanguages;
import com.sterul.opencookbookapiserver.services.openfoodfacts.OpenFoodFactsService;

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
    private static final int MOST_OF_OPEN_FOOD_FACTS = 25;
    private static final int MOST_BRANDS = 5;

    private final DiaryProductService products;
    private final DiaryEntryService entries;
    private final CatalogueSearchService catalogue;
    private final OpenFoodFactsService openFoodFacts;
    private final UserLanguages languages;
    private final AuditContext audit;

    public DiaryFoodController(DiaryProductService products, DiaryEntryService entries, CatalogueSearchService catalogue,
            OpenFoodFactsService openFoodFacts, UserLanguages languages, AuditContext audit, SignedInUserService signedInUser) {
        super(signedInUser);
        this.products = products;
        this.entries = entries;
        this.catalogue = catalogue;
        this.openFoodFacts = openFoodFacts;
        this.languages = languages;
        this.audit = audit;
    }

    @Operation(summary = "Search plain foods and products", description = "Recipes are searched in the app.")
    @GetMapping
    public DiaryFoodSearchResponse search(@RequestParam @NotBlank @Size(max = 120) String query) {
        var user = getDiaryKeeper();
        var language = languages.forUser(user).getLanguage();
        var plainFoods = catalogue.search(query, language, MOST_PLAIN_FOODS).stream().map(CatalogueSearchService.Found::food).toList();
        var found = products.search(query, MOST_PRODUCTS, user);
        var foundThere = openFoodFacts.search(query, language, MOST_OF_OPEN_FOOD_FACTS);
        var last = entries.lastAmounts(plainFoods, found, foundThere, user);
        return new DiaryFoodSearchResponse(
                plainFoods.stream().map(food -> FoodOrProductResponse.of(food, language, last.of(food))).toList(),
                found.stream().map(product -> FoodOrProductResponse.of(product, user, last.of(product))).toList(),
                foundThere.stream().map(product -> FoodOrProductResponse.of(product, last.of(product))).toList());
    }

    @Operation(summary = "The products you entered")
    @GetMapping("/mine")
    public List<FoodOrProductResponse> getMine() {
        var user = getDiaryKeeper();
        var mine = products.enteredBy(user);
        var last = entries.lastAmounts(List.of(), mine, List.of(), user);
        return mine.stream().map(product -> FoodOrProductResponse.of(product, user, last.of(product))).toList();
    }

    @Operation(summary = "Brands to choose from while typing one",
            description = "Your own, your household's, and those enough households entered.")
    @GetMapping("/brands")
    public BrandsResponse getBrands(@RequestParam @NotBlank @Size(max = DiaryProduct.MAX_BRAND_LENGTH) String query) {
        return new BrandsResponse(products.brands(query, MOST_BRANDS, getDiaryKeeper()));
    }

    @Operation(summary = "What a scanned barcode is, here and at Open Food Facts",
            description = "Own is your entry, else your household's, else the one shared with everybody.")
    @GetMapping("/scan/{barcode}")
    public ScannedProductResponse scan(@PathVariable String barcode) {
        var user = getDiaryKeeper();
        var gtin = Barcode.gtin(barcode);
        return new ScannedProductResponse(
                products.findByBarcode(gtin, user).map(product -> response(product, user)).orElse(null),
                openFoodFacts.find(gtin).map(product -> FoodOrProductResponse.of(product,
                        entries.lastAmounts(List.of(), List.of(), List.of(product), user).of(product))).orElse(null));
    }

    @Operation(summary = "What a barcode is among the products entered here",
            description = "Your own entry, else your household's, else the one shared with everybody. RESOURCE_NOT_FOUND "
                    + "for one nobody told you about, even if others entered it.")
    @GetMapping("/barcode/{barcode}")
    public FoodOrProductResponse getByBarcode(@PathVariable String barcode) {
        var user = getDiaryKeeper();
        return products.findByBarcode(Barcode.gtin(barcode), user).map(product -> response(product, user))
                .orElseThrow(ElementNotFound::new);
    }

    @Operation(summary = "A product you can use")
    @GetMapping("/{id}")
    public FoodOrProductResponse get(@PathVariable Long id) {
        var user = getDiaryKeeper();
        return products.findUsable(id, user).map(product -> response(product, user)).orElseThrow(ElementNotFound::new);
    }

    @Operation(summary = "Say how big a package and a piece of a product are",
            description = "Counts for you and your household, and for everybody once enough households said the same. "
                    + "The answer may be another product: your own version of one shared with everybody.")
    @Audited(AuditAction.DIARY_FOOD_UPDATED)
    @PutMapping("/{id}/sizes")
    public FoodOrProductResponse setSizes(@PathVariable Long id, @Valid @RequestBody ProductSizesRequest request) {
        var user = getDiaryKeeper();
        return saved(products.setSizes(id, request.packageSize(), request.portion() == null ? null : request.portion().toPortionSize(), user), user);
    }

    @Operation(summary = "Say what a barcode is",
            description = "Seen by you and your household, and by everybody once enough households entered the same.")
    @Audited(AuditAction.DIARY_PRODUCT_SAVED)
    @PutMapping("/barcode/{barcode}")
    public FoodOrProductResponse saveProduct(@PathVariable String barcode, @Valid @RequestBody DiaryProductRequest request, Version client) {
        var user = getDiaryKeeper();
        return saved(products.enterProduct(Barcode.gtin(barcode), request.toDescription(knowsNoBrands(client)), user), user);
    }

    @Operation(summary = "Add a product of your own without a barcode")
    @Audited(AuditAction.DIARY_FOOD_ADDED)
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public FoodOrProductResponse add(@Valid @RequestBody DiaryProductRequest request, Version client) {
        var user = getDiaryKeeper();
        return saved(products.add(request.toDescription(knowsNoBrands(client)), user), user);
    }

    @Operation(summary = "Change a product you entered")
    @Audited(AuditAction.DIARY_FOOD_UPDATED)
    @PutMapping("/{id}")
    public FoodOrProductResponse update(@PathVariable Long id, @Valid @RequestBody DiaryProductRequest request, Version client) {
        var user = getDiaryKeeper();
        return saved(products.update(id, request.toDescription(knowsNoBrands(client)), user), user);
    }

    @Operation(summary = "Delete a product you entered", description = "Diary entries of it stay.")
    @Audited(AuditAction.DIARY_FOOD_DELETED)
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        products.delete(id, getDiaryKeeper());
    }

    private static boolean knowsNoBrands(Version client) {
        return ApiLevel.atMost(client, ApiLevel.L8);
    }

    private FoodOrProductResponse saved(DiaryProduct product, CookpalUser user) {
        audit.target(product.getId());
        return response(product, user);
    }

    private FoodOrProductResponse response(DiaryProduct product, CookpalUser user) {
        return FoodOrProductResponse.of(product, user, entries.lastAmounts(List.of(), List.of(product), List.of(), user).of(product));
    }
}
