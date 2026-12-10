package com.sterul.opencookbookapiserver.controllers;

import java.io.IOException;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.sterul.opencookbookapiserver.configurations.audit.Audited;
import com.sterul.opencookbookapiserver.controllers.responses.RecipeImageResponse;
import com.sterul.opencookbookapiserver.controllers.support.RecipeImageResponses;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.services.RecipeImageService;
import com.sterul.opencookbookapiserver.services.SignedInUserService;
import com.sterul.opencookbookapiserver.services.audit.AuditContext;
import com.sterul.opencookbookapiserver.services.exceptions.ElementNotFound;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.extern.slf4j.Slf4j;

@RestController
@RequestMapping("/api/v1/recipes-images")
@Tag(name = "Recipe images", description = "Managing recipe images")
@Slf4j
public class RecipeImagesController extends BaseController {

    private final RecipeImageService recipeImageService;
    private final AuditContext audit;

    public RecipeImagesController(RecipeImageService recipeImageService,
            SignedInUserService signedInUser, AuditContext audit) {
        super(signedInUser);
        this.recipeImageService = recipeImageService;
        this.audit = audit;
    }

    @Operation(summary = "Fetch single recipe image")
    @GetMapping(value = "/{uuid}", produces = MediaType.IMAGE_JPEG_VALUE)
    public ResponseEntity<byte[]> getRecipeImage(@Valid @NotBlank @PathVariable String uuid) {

        requireAccessTo(uuid);
        return RecipeImageResponses.servePrivately(() -> recipeImageService.getImage(uuid), uuid);
    }

    @Operation(summary = "Fetch single recipe image thumbnail")
    @GetMapping(value = "/thumbnail/{uuid}", produces = MediaType.IMAGE_JPEG_VALUE)
    public ResponseEntity<byte[]> getRecipeThumbnailImage(@Valid @NotBlank @PathVariable String uuid) {

        requireAccessTo(uuid);
        return RecipeImageResponses.servePrivately(() -> recipeImageService.getThumbnailImage(uuid), uuid);
    }

    @Operation(summary = "Upload a new image", description = "Upload an image as multipart file. The images uuid can later on be assigned to a recipe. If they are not assigned they will be deleted after a while")
    @Audited(AuditAction.RECIPE_IMAGE_UPLOADED)
    @PostMapping(value = "", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public RecipeImageResponse uploadRecipeImage(@Valid @RequestParam("image") MultipartFile multipartFile)
            throws IOException {
        var image = recipeImageService.saveNewImage(multipartFile.getInputStream(), multipartFile.getSize(),
                getLoggedInUser());
        audit.target(image.getUuid());
        return RecipeImageResponse.fromEntity(image);
    }

    @Operation(summary = "Delete an image")
    @Audited(AuditAction.RECIPE_IMAGE_DELETED)
    @DeleteMapping("/{uuid}")
    public void deleteImage(@Valid @NotBlank @PathVariable String uuid) {
        requireOwnershipOf(uuid);

        try {
            recipeImageService.deleteImage(uuid);
        } catch (IOException e) {
            log.warn("Exception while deleting image {}", uuid, e);
            throw new ElementNotFound();
        }
    }

    /**
     * Refuses with "not found" rather than "not allowed", deliberately: answering differently
     * for a recipe that exists but belongs to somebody else would let anyone count the recipes
     * on this server by walking the ids.
     */
    private void requireAccessTo(String uuid) {
        if (!recipeImageService.hasAccessPermissionToRecipeImage(uuid, getLoggedInUser())) {
            throw new ElementNotFound();
        }
    }

    private void requireOwnershipOf(String uuid) {
        if (!recipeImageService.ownsImage(uuid, getLoggedInUser())) {
            throw new ElementNotFound();
        }
    }
}
