package com.sterul.opencookbookapiserver.controllers.diary.responses;

import java.util.List;

/** @param targets oldest first; each counts until the next one starts */
public record DiaryDaysResponse(List<DiaryEntryResponse> entries, List<DiaryTargetResponse> targets) {
}
