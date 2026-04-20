package com.eaglepoint.campus.domain.usecase;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.AuditLogEntity;
import com.eaglepoint.campus.data.entity.ChargebackRuleEntity;
import com.eaglepoint.campus.data.entity.ReservationEntity;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Settles reservations that have reached a terminal, post-service state (checked_out or timed_out).
 * Chargeback amount is computed against the active rule for parking reservations; other resource
 * types record a zero-amount settlement marker so downstream reports/audit remain consistent.
 * Rows already marked settledFlag = 1 are skipped so repeated worker runs are idempotent.
 */
public class WorkloadSettlementUseCase {
    private final AppDatabase db;
    public WorkloadSettlementUseCase(AppDatabase db) { this.db = db; }

    public int runOnce() {
        long now = System.currentTimeMillis();
        ChargebackRuleEntity rule = db.parking().defaultActiveRule();
        List<ReservationEntity> eligible = db.reservations().findSettlementEligible();
        int settled = 0;
        for (ReservationEntity r : eligible) {
            final ReservationEntity cap = r;
            final int[] ok = {0};
            db.runInTransaction(() -> {
                int rows = db.reservations().markSettled(cap.id, now);
                if (rows != 1) return; // already settled by a parallel run
                BigDecimal amount = "parking_space".equals(cap.resourceType)
                        ? ChargebackCalculator.compute(cap.startTime, cap.endTime, rule)
                        : BigDecimal.ZERO.setScale(2, java.math.RoundingMode.HALF_UP);
                AuditLogEntity a = new AuditLogEntity();
                a.id = UUID.randomUUID().toString();
                a.entityType = "reservation_settlement"; a.entityId = cap.id;
                a.actorUserId = null; a.actionType = "settle";
                a.beforeSummary = cap.state;
                a.afterSummary = "amount_usd=" + amount.toPlainString()
                        + ";resourceType=" + cap.resourceType;
                a.createdAt = now;
                db.governance().insertAudit(a);
                ok[0] = 1;
            });
            settled += ok[0];
        }
        return settled;
    }
}
