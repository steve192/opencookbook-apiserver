package com.sterul.opencookbookapiserver.controllers.admin;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.sterul.opencookbookapiserver.configurations.audit.Audited;
import com.sterul.opencookbookapiserver.controllers.admin.requests.AdminProductConfirmationsRequest;
import com.sterul.opencookbookapiserver.controllers.admin.responses.AdminDiaryProductsResponse;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.services.diary.ProductSharing;
import com.sterul.opencookbookapiserver.services.instance.InstanceSettingsService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping(AdminPaths.BASE + "/diary-foods")
@Tag(name = "Scanned products", description = "What people entered for barcodes, and when everybody sees it")
public class AdminDiaryProductController {

    private final ProductSharing sharing;
    private final InstanceSettingsService settings;

    public AdminDiaryProductController(ProductSharing sharing, InstanceSettingsService settings) {
        this.sharing = sharing;
        this.settings = settings;
    }

    @Operation(summary = "Every scanned product", description = "Never says who entered one.")
    @GetMapping
    public AdminDiaryProductsResponse getProducts() {
        return new AdminDiaryProductsResponse(settings.getProductConfirmations(),
                sharing.products().stream().map(AdminDiaryProductsResponse.Product::of).toList());
    }

    @Operation(summary = "Share a product with everybody now")
    @Audited(AuditAction.ADMIN_PRODUCT_SHARED)
    @PostMapping("/{id}/share")
    public AdminDiaryProductsResponse shareNow(@PathVariable Long id) {
        sharing.shareNow(id);
        return getProducts();
    }

    @Operation(summary = "After how many households a product is shared",
            description = "Lowering it shares the products that now have enough; raising it takes none back.")
    @Audited(AuditAction.ADMIN_PRODUCT_CONFIRMATIONS_CHANGED)
    @PutMapping("/confirmations")
    public AdminDiaryProductsResponse setConfirmations(@Valid @RequestBody AdminProductConfirmationsRequest request) {
        sharing.setConfirmations(request.households());
        return getProducts();
    }
}
