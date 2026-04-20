package com.eaglepoint.campus.domain.usecase;

import com.eaglepoint.campus.data.entity.ChargebackRuleEntity;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Parking chargeback calculator.
 * Policy: first N free minutes, then hourly at rate. Billed minutes are rounded up to next hour
 * before applying hourly rate; final amount rounded to 2 decimals HALF_UP. Documented in ASSUMPTIONS.md.
 */
public final class ChargebackCalculator {
    public static BigDecimal compute(long startMs, long endMs, ChargebackRuleEntity rule) {
        if (rule == null) return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        long durationMs = Math.max(0, endMs - startMs);
        long minutes = durationMs / 60_000L;
        long billable = minutes - rule.freeMinutes;
        if (billable <= 0) return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        long hours = (billable + 59) / 60; // ceil to next hour
        BigDecimal total = BigDecimal.valueOf(rule.hourlyRateUsd).multiply(BigDecimal.valueOf(hours));
        return total.setScale(2, RoundingMode.HALF_UP);
    }

    private ChargebackCalculator() {}
}
