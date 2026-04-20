package com.eaglepoint.campus;

import com.eaglepoint.campus.data.entity.ChargebackRuleEntity;
import com.eaglepoint.campus.domain.usecase.ChargebackCalculator;

import org.junit.Test;

import java.math.BigDecimal;

import static org.junit.Assert.assertEquals;

public class ChargebackCalculatorTest {
    private ChargebackRuleEntity rule() {
        ChargebackRuleEntity r = new ChargebackRuleEntity();
        r.freeMinutes = 30; r.hourlyRateUsd = 2.00; r.activeFlag = true;
        return r;
    }
    @Test public void freeWindow_zero() {
        assertEquals(new BigDecimal("0.00"),
                ChargebackCalculator.compute(0, 25 * 60_000L, rule()));
    }
    @Test public void thirtyOneMinutes_oneHour() {
        assertEquals(new BigDecimal("2.00"),
                ChargebackCalculator.compute(0, 31 * 60_000L, rule()));
    }
    @Test public void ninetyMinutes_oneBillableHour() {
        // 90 - 30 = 60 billable minutes = 1 hour
        assertEquals(new BigDecimal("2.00"),
                ChargebackCalculator.compute(0, 90 * 60_000L, rule()));
    }
    @Test public void ninetyOneMinutes_twoBillableHours() {
        assertEquals(new BigDecimal("4.00"),
                ChargebackCalculator.compute(0, 91 * 60_000L, rule()));
    }
}
