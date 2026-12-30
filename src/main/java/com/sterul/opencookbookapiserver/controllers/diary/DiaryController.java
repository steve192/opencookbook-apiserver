package com.sterul.opencookbookapiserver.controllers.diary;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.hibernate.validator.constraints.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.accept.SemanticApiVersionParser.Version;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.sterul.opencookbookapiserver.configurations.audit.Audited;
import com.sterul.opencookbookapiserver.controllers.diary.requests.DiaryEntryRequest;
import com.sterul.opencookbookapiserver.controllers.diary.requests.DiaryTargetRequest;
import com.sterul.opencookbookapiserver.controllers.diary.responses.DiaryDaysResponse;
import com.sterul.opencookbookapiserver.controllers.diary.responses.DiaryEntryResponse;
import com.sterul.opencookbookapiserver.controllers.diary.responses.DiaryHabitResponse;
import com.sterul.opencookbookapiserver.controllers.diary.responses.DiaryStatisticsResponse;
import com.sterul.opencookbookapiserver.controllers.diary.responses.DiaryTargetResponse;
import com.sterul.opencookbookapiserver.controllers.support.PlanScopes;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.entities.diary.DiaryEntry;
import com.sterul.opencookbookapiserver.errors.ApiErrorCode;
import com.sterul.opencookbookapiserver.errors.ApiException;
import com.sterul.opencookbookapiserver.services.SignedInUserService;
import com.sterul.opencookbookapiserver.services.diary.DiaryCsv;
import com.sterul.opencookbookapiserver.services.diary.DiaryEntryService;
import com.sterul.opencookbookapiserver.services.diary.DiaryStatisticsService;
import com.sterul.opencookbookapiserver.services.diary.DiaryTargetService;
import com.sterul.opencookbookapiserver.services.instance.ApiLevel;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping(DiaryPaths.BASE)
@Tag(name = "Food diary", description = "What somebody ate. Only they can read it")
public class DiaryController extends DiaryControllerBase {

    /** A little over a year, for the longest statistics. */
    private static final int MOST_DAYS = 400;
    private static final MediaType CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);

    private final DiaryEntryService entries;
    private final DiaryTargetService targets;
    private final DiaryStatisticsService statistics;
    private final PlanScopes planScopes;

    public DiaryController(DiaryEntryService entries, DiaryTargetService targets, DiaryStatisticsService statistics,
            PlanScopes planScopes, SignedInUserService signedInUser) {
        super(signedInUser);
        this.entries = entries;
        this.targets = targets;
        this.statistics = statistics;
        this.planScopes = planScopes;
    }

    @Operation(summary = "What you ate on these days, and every target you had")
    @GetMapping("/days")
    public DiaryDaysResponse getDays(@RequestParam @DateTimeFormat(iso = ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = ISO.DATE) LocalDate to) {
        requireReasonable(from, to);
        var user = getDiaryKeeper();
        return new DiaryDaysResponse(
                entries.between(from, to, user).stream().map(this::response).toList(),
                targets.all(user).stream().map(DiaryTargetResponse::of).toList());
    }

    @Operation(summary = "Add or change an entry",
            description = "The app chooses the id, so sending an entry again is harmless. What it came from may be "
                    + "gone by the time it arrives; the entry is kept all the same.")
    @Audited(AuditAction.DIARY_ENTRY_SAVED)
    @PutMapping("/entries/{id}")
    public DiaryEntryResponse saveEntry(@PathVariable @UUID String id, @Valid @RequestBody DiaryEntryRequest request, Version client) {
        var user = getDiaryKeeper();
        return response(entries.save(id, request.toEaten(client), user, planScopes.allVisibleTo(user)));
    }

    @Operation(summary = "Take an entry out of the diary")
    @Audited(AuditAction.DIARY_ENTRY_DELETED)
    @DeleteMapping("/entries/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteEntry(@PathVariable @UUID String id) {
        entries.delete(id, getDiaryKeeper());
    }

    @Operation(summary = "What you often have", description = "From the last weeks, the most frequent first.")
    @GetMapping("/often")
    public List<DiaryHabitResponse> getOften(@RequestParam @DateTimeFormat(iso = ISO.DATE) LocalDate today) {
        return entries.often(today, getDiaryKeeper()).stream()
                .map(habit -> new DiaryHabitResponse(response(habit.last()), habit.times()))
                .toList();
    }

    @Operation(summary = "Set your target from a day on", description = "The days before keep theirs.")
    @Audited(AuditAction.DIARY_TARGET_CHANGED)
    @PutMapping("/targets/current")
    public DiaryTargetResponse setTarget(@Valid @RequestBody DiaryTargetRequest request, Version client) {
        var user = getDiaryKeeper();
        // Apps of level 8 know nothing about dividing a day.
        return DiaryTargetResponse.of(ApiLevel.atMost(client, ApiLevel.L8)
                ? targets.setDividedAsBefore(request.validFrom(), request.toGoal(), user)
                : targets.set(request.validFrom(), request.toGoal(), user));
    }

    @Operation(summary = "What a period adds up to")
    @GetMapping("/statistics")
    public DiaryStatisticsResponse getStatistics(@RequestParam @DateTimeFormat(iso = ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = ISO.DATE) LocalDate to) {
        requireReasonable(from, to);
        return DiaryStatisticsResponse.of(statistics.between(from, to, getDiaryKeeper()), this::response);
    }

    @Operation(summary = "Your whole diary as a spreadsheet file")
    @GetMapping("/export")
    public ResponseEntity<String> export() {
        return ResponseEntity.ok().contentType(CSV).body(DiaryCsv.of(entries.all(getLoggedInUser())));
    }

    @Operation(summary = "Delete your diary",
            description = "Entries, targets and what only you cooked without a recipe. Products and pots you entered stay.")
    @Audited(AuditAction.DIARY_DELETED)
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteDiary() {
        entries.deleteDiary(getLoggedInUser());
    }

    private DiaryEntryResponse response(DiaryEntry entry) {
        return DiaryEntryResponse.of(entry, entries.pictured(entry));
    }

    private static void requireReasonable(LocalDate from, LocalDate to) {
        if (to.isBefore(from) || ChronoUnit.DAYS.between(from, to) > MOST_DAYS) {
            throw new ApiException(ApiErrorCode.VALIDATION_FAILED, "Not a period a diary is read in");
        }
    }
}
