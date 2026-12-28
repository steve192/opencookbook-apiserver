package com.sterul.opencookbookapiserver.controllers.diary.responses;

/** @param last as they had it last, to add it again */
public record DiaryHabitResponse(DiaryEntryResponse last, long times) {
}
