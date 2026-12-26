package com.sterul.opencookbookapiserver.controllers.ml.responses;

/** Whether somebody donated scans that could stay when their account is deleted. */
public record DonatedScansResponse(boolean canOutliveAccount) {
}
