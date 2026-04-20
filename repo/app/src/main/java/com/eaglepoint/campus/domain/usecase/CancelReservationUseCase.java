package com.eaglepoint.campus.domain.usecase;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.AccountBalanceEntity;
import com.eaglepoint.campus.data.entity.AuditLogEntity;
import com.eaglepoint.campus.data.entity.ParkingSpaceEntity;
import com.eaglepoint.campus.data.entity.ReservationEntity;
import com.eaglepoint.campus.data.entity.ReservationHistoryEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.ErrorCodes;
import com.eaglepoint.campus.domain.Result;
import com.eaglepoint.campus.domain.security.ScopePolicy;

import java.util.UUID;

public class CancelReservationUseCase {
    public static final long LATE_WINDOW_MS = 2L * 60 * 60 * 1000;
    public static final int LATE_PENALTY_PTS = 10;

    private final AppDatabase db;
    private final ScopePolicy scope;
    public CancelReservationUseCase(AppDatabase db, ScopePolicy scope) { this.db = db; this.scope = scope; }

    public Result<ReservationEntity> run(UserEntity actor, String reservationId, String reason) {
        ReservationEntity r = db.reservations().findById(reservationId);
        if (r == null) return Result.err(ErrorCodes.VALIDATION, "not found");
        Result<Void> authz = scope.assertReservationMutation(actor, r);
        if (!authz.ok) return Result.err(authz.error.code, authz.error.message);
        if (!("draft".equals(r.state) || "confirmed".equals(r.state) || "rescheduled".equals(r.state)))
            return Result.err(ErrorCodes.INVALID_STATE, "cannot cancel: " + r.state);

        long now = System.currentTimeMillis();
        // A cancellation is "late" whenever the reservation is a scheduled future commitment
        // (confirmed OR rescheduled) and we're within the late window of the start time. Limiting
        // this to "confirmed" alone let users reschedule-then-cancel to dodge the penalty.
        boolean late = (r.startTime - now) <= LATE_WINDOW_MS
                && ("confirmed".equals(r.state) || "rescheduled".equals(r.state));

        final Result<ReservationEntity>[] out = new Result[1];
        db.runInTransaction(() -> {
            int rows = db.reservations().casState(r.id, r.state, r.optimisticLockVersion, "canceled", now);
            if (rows != 1) { out[0] = Result.err(ErrorCodes.OPTIMISTIC_LOCK, "state changed"); return; }

            db.reservations().releaseLocks(r.id, now);
            if ("parking_space".equals(r.resourceType)) {
                ParkingSpaceEntity sp = db.parking().findSpace(r.resourceId);
                if (sp != null) {
                    int cas = db.parking().casSpaceStatus(sp.id, sp.status, sp.optimisticLockVersion, "available");
                    if (cas == 1) SpaceHistoryRecorder.record(db, sp.id, sp.status, "available", actor.id, "cancel", now);
                }
            } else if (CreateReservationUseCase.isInventoryResourceType(r.resourceType)) {
                db.inventory().increment(r.resourceId, now);
            } else if ("service_counter".equals(r.resourceType)) {
                db.inventory().decrementOccupancy(r.resourceId, now);
            }

            ReservationHistoryEntity h = new ReservationHistoryEntity();
            h.id = UUID.randomUUID().toString();
            h.reservationId = r.id; h.oldState = r.state; h.newState = "canceled";
            h.actorUserId = actor.id; h.reason = reason; h.createdAt = now;
            db.reservations().insertHistory(h);

            if (late) {
                // Breach semantics (Option B): primary lifecycle state is 'canceled'; breachFlag
                // is set so filters/history/reporting can surface the breach consistently.
                db.reservations().setBreachFlag(r.id, true, now);

                ReservationHistoryEntity bh = new ReservationHistoryEntity();
                bh.id = UUID.randomUUID().toString();
                bh.reservationId = r.id; bh.oldState = "canceled"; bh.newState = "breach";
                bh.actorUserId = actor.id; bh.reason = "late_cancel"; bh.createdAt = now;
                db.reservations().insertHistory(bh);

                AccountBalanceEntity bal = db.governance().balance(r.requesterUserId);
                if (bal == null) {
                    bal = new AccountBalanceEntity();
                    bal.userId = r.requesterUserId;
                    bal.pointsBalance = 100;
                    bal.updatedAt = now;
                    db.governance().upsertBalance(bal);
                }
                db.governance().deduct(r.requesterUserId, LATE_PENALTY_PTS, now);

                com.eaglepoint.campus.data.entity.BreachEventEntity be = new com.eaglepoint.campus.data.entity.BreachEventEntity();
                be.id = UUID.randomUUID().toString();
                be.userId = r.requesterUserId; be.reservationId = r.id; be.breachType = "late_cancel"; be.createdAt = now;
                db.governance().insertBreach(be);

                long since = now - 30L * 24 * 60 * 60 * 1000;
                int count = db.governance().breachCount(r.requesterUserId, since);
                if (count >= 3) {
                    com.eaglepoint.campus.data.entity.FreezeRecordEntity f = new com.eaglepoint.campus.data.entity.FreezeRecordEntity();
                    f.id = UUID.randomUUID().toString();
                    f.userId = r.requesterUserId;
                    f.startAt = now;
                    f.endAt = now + 7L * 24 * 60 * 60 * 1000;
                    f.triggerRule = "3_breaches_30d";
                    db.governance().insertFreeze(f);
                }
            }

            AuditLogEntity a = new AuditLogEntity();
            a.id = UUID.randomUUID().toString();
            a.entityType = "reservation"; a.entityId = r.id;
            a.actorUserId = actor.id; a.actionType = "cancel";
            a.beforeSummary = r.state; a.afterSummary = "canceled";
            a.createdAt = now;
            db.governance().insertAudit(a);

            out[0] = Result.ok(db.reservations().findById(r.id), r.id);
        });
        return out[0];
    }
}
