package com.sterul.opencookbookapiserver.controllers.admin.responses;

import com.sterul.opencookbookapiserver.services.instance.StorageUsage;

/** @param lastMeasurement null until the first measurement after the start is done */
public record AdminStorageResponse(StorageUsage lastMeasurement) {
}
