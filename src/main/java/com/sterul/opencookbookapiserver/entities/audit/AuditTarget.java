package com.sterul.opencookbookapiserver.entities.audit;

/** The kind of entity an action was taken on. Capabilities such as share ids and invite tokens are never targets. */
public enum AuditTarget {
    USER,
    RECIPE,
    RECIPE_COLLECTION,
    RECIPE_IMAGE,
    INGREDIENT,
    CATALOGUE_FOOD,
    NAME_RULE,
    HOUSEHOLD,
    API_KEY,
    SCAN,
    WEEKPLAN_DAY,
    PLANNING_PROFILE,
    PLAN_DRAFT,
    SHOPPING_LIST,
    SHOPPING_REGULAR,
    SHOPPING_STAPLE,
    DIARY_ENTRY,
    DIARY_FOOD,
    COOKED_DISH,
    KITCHEN_POT,
    CLASSIFICATION_RUN,
    RELINK_RUN
}
