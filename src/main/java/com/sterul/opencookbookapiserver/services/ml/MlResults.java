package com.sterul.opencookbookapiserver.services.ml;

import java.util.Optional;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import com.sterul.opencookbookapiserver.errors.ApiErrorCode;

/** Reads what the subsystem returned for a finished job. */
public final class MlResults {

    private static final Gson GSON = new Gson();

    private MlResults() {
    }

    /** @throws MlSubsystemException when it is not of that type at all */
    public static <T> Optional<T> read(String resultJson, Class<T> type) {
        try {
            return Optional.ofNullable(GSON.fromJson(resultJson, type));
        } catch (JsonSyntaxException e) {
            throw new MlSubsystemException(ApiErrorCode.SCAN_FAILED, "The subsystem's result could not be read", e);
        }
    }

    /** For a result that lacks what it is about. */
    public static MlSubsystemException incomplete() {
        return new MlSubsystemException(ApiErrorCode.SCAN_FAILED, "The subsystem's result is incomplete");
    }
}
