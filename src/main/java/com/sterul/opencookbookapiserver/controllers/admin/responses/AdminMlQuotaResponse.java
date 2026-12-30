package com.sterul.opencookbookapiserver.controllers.admin.responses;

import java.util.List;
import java.util.Map;

import com.sterul.opencookbookapiserver.services.ml.ScanAllowance;

/**
 * How much of today's scan allowances each person has used.
 *
 * @param dailyLimits per person, or 0 when there is no limit
 * @param users       only people who have run a scan today; everyone else has used nothing
 */
public record AdminMlQuotaResponse(Map<ScanAllowance, Integer> dailyLimits, List<Usage> users) {

    /** @param used without the allowances they used nothing of */
    public record Usage(Long userId, String emailAddress, Map<ScanAllowance, Long> used) {

        public long total() {
            return used.values().stream().mapToLong(Long::longValue).sum();
        }
    }
}
