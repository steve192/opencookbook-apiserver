package com.sterul.opencookbookapiserver.controllers.diary;

import com.sterul.opencookbookapiserver.configurations.features.RequiresFeature;
import com.sterul.opencookbookapiserver.controllers.BaseController;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.features.Feature;
import com.sterul.opencookbookapiserver.errors.ApiErrorCode;
import com.sterul.opencookbookapiserver.errors.ApiException;
import com.sterul.opencookbookapiserver.services.SignedInUserService;

/** Everything of the diary is only for people who have the feature and agreed to keep one. */
@RequiresFeature(Feature.FOOD_DIARY)
abstract class DiaryControllerBase extends BaseController {

    protected DiaryControllerBase(SignedInUserService signedInUser) {
        super(signedInUser);
    }

    /** Without their consent nothing about what they eat is stored. */
    protected CookpalUser getDiaryKeeper() {
        var user = getLoggedInUser();
        if (!Boolean.TRUE.equals(user.getFoodDiary())) {
            throw new ApiException(ApiErrorCode.ACCESS_DENIED, "This account keeps no food diary");
        }
        return user;
    }
}
