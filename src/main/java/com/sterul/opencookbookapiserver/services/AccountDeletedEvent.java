package com.sterul.opencookbookapiserver.services;

import java.util.Locale;

import com.sterul.opencookbookapiserver.entities.account.CookpalUser;

/**
 * An account is being deleted, published within the transaction that does it.
 *
 * @param keepsDonatedScans whether scans donated to improve recognition stay without the account
 */
public record AccountDeletedEvent(CookpalUser user, Locale language, boolean forInactivity,
        boolean keepsDonatedScans) {
}
