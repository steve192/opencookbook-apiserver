package com.sterul.opencookbookapiserver.controllers.responses;

import java.util.List;

import com.sterul.opencookbookapiserver.entities.account.StartPage;
import com.sterul.opencookbookapiserver.entities.diary.DiaryMeal;
import com.sterul.opencookbookapiserver.entities.features.Feature;
import com.sterul.opencookbookapiserver.entities.shopping.ShoppingProvider;

import lombok.Data;

@Data
public class UserInfoResponse {
    String email;
    /** Null while the account never set one; fellow members then see a masked address. */
    String displayName;
    boolean onboarded;
    /** Null until the first shopping import asked. */
    ShoppingProvider shoppingProvider;
    boolean shoppingSuggestions;
    /** Null for an account that never told; the app then keeps its own until it signs in again. */
    String language;
    List<String> roles;

    /** What this account can already use of what is still being tried out. */
    List<Feature> features;

    /** Whether they keep a food diary; null while nobody asked them. */
    Boolean foodDiary;

    StartPage startPage;

    /** The meals their diary leaves out. */
    List<DiaryMeal> hiddenDiaryMeals;
}
