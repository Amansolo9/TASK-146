package com.eaglepoint.campus.domain.usecase;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.AuditLogEntity;
import com.eaglepoint.campus.data.entity.ReservationEntity;
import com.eaglepoint.campus.data.entity.ReservationHistoryEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.ErrorCodes;
import com.eaglepoint.campus.domain.Result;
import com.eaglepoint.campus.domain.security.ScopePolicy;

import java.util.UUID;

/** Shift a confirmed/rescheduled reservation to a new time window (same resource). */
public class RescheduleReservationUseCase {
    private final AppDatabase db;
    private final ScopePolicy scope;
    public RescheduleReservationUseCase(AppDatabase db, ScopePolicy scope) { this.db = db; this.scope = scope; }

    public Result<ReservationEntity> run(UserEntity actor, String reservationId, long newStart, long newEnd) {
        if (newEnd <= newStart) return Result.err(ErrorCodes.VALIDATION, "invalid window");
        ReservationEntity r = db.reservations().findById(reservationId);
        if (r == null) return Result.err(ErrorCodes.VALIDATION, "not found");
        Result<Void> authz = scope.assertReservationMutation(actor, r);
        if (!authz.ok) return Result.err(authz.error.code, authz.error.message);
        if (!("confirmed".equals(r.state) || "rescheduled".equals(r.state)))
            return Result.err(ErrorCodes.INVALID_STATE, "cannot reschedule: " + r.state);

        long now = System.currentTimeMillis();
        final Result<ReservationEntity>[] out = new Result[1];
        db.runInTransaction(() -> {
            int rows = db.reservations().casState(r.id, r.state, r.optimisticLockVersion, "rescheduled", now);
            if (rows != 1) { out[0] = Result.err(ErrorCodes.OPTIMISTIC_LOCK, "state changed"); return; }
            db.reservations().updateTimes(r.id, newStart, newEnd, now);

            ReservationHistoryEntity h = new ReservationHistoryEntity();
            h.id = UUID.randomUUID().toString();
            h.reservationId = r.id; h.oldState = r.state; h.newState = "rescheduled";
            h.actorUserId = actor.id; h.reason = "reschedule"; h.createdAt = now;
            db.reservations().insertHistory(h);

            AuditLogEntity a = new AuditLogEntity();
            a.id = UUID.randomUUID().toString();
            a.entityType = "reservation"; a.entityId = r.id;
            a.actorUserId = actor.id; a.actionType = "reschedule";
            a.beforeSummary = r.startTime + ".." + r.endTime;
            a.afterSummary = newStart + ".." + newEnd;
            a.createdAt = now;
            db.governance().insertAudit(a);

            out[0] = Result.ok(db.reservations().findById(r.id), r.id);
        });
        return out[0];
    }
}
