package com.eaglepoint.campus.domain.usecase;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.AuditLogEntity;
import com.eaglepoint.campus.data.entity.ParkingSpaceEntity;
import com.eaglepoint.campus.data.entity.ReservationEntity;
import com.eaglepoint.campus.data.entity.ReservationHistoryEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.ErrorCodes;
import com.eaglepoint.campus.domain.Result;
import com.eaglepoint.campus.domain.security.ScopePolicy;

import java.util.UUID;

/** Check-in/out with object-level authorization via ScopePolicy. */
public class CheckInOutUseCase {
    private final AppDatabase db;
    private final ScopePolicy scope;

    public CheckInOutUseCase(AppDatabase db, ScopePolicy scope) { this.db = db; this.scope = scope; }

    public Result<ReservationEntity> checkIn(UserEntity actor, String reservationId) {
        return transition(actor, reservationId, "checked_in", "confirmed");
    }
    public Result<ReservationEntity> checkOut(UserEntity actor, String reservationId) {
        return transition(actor, reservationId, "checked_out", "checked_in");
    }

    private Result<ReservationEntity> transition(UserEntity actor, String id, String newState, String expected) {
        ReservationEntity r = db.reservations().findById(id);
        if (r == null) return Result.err(ErrorCodes.VALIDATION, "not found");
        Result<Void> authz = scope.assertReservationMutation(actor, r);
        if (!authz.ok) return Result.err(authz.error.code, authz.error.message);
        if (!expected.equals(r.state) && !(expected.equals("confirmed") && "rescheduled".equals(r.state)))
            return Result.err(ErrorCodes.INVALID_STATE, "cannot " + newState + " from " + r.state);
        long now = System.currentTimeMillis();
        final Result<ReservationEntity>[] out = new Result[1];
        db.runInTransaction(() -> {
            int rows = db.reservations().casState(r.id, r.state, r.optimisticLockVersion, newState, now);
            if (rows != 1) { out[0] = Result.err(ErrorCodes.OPTIMISTIC_LOCK, "state changed"); return; }
            if ("checked_in".equals(newState) && "parking_space".equals(r.resourceType)) {
                ParkingSpaceEntity sp = db.parking().findSpace(r.resourceId);
                if (sp != null) {
                    int cas = db.parking().casSpaceStatus(sp.id, sp.status, sp.optimisticLockVersion, "occupied");
                    if (cas == 1) SpaceHistoryRecorder.record(db, sp.id, sp.status, "occupied", actor.id, "check_in", now);
                }
            }
            if ("checked_out".equals(newState)) {
                db.reservations().releaseLocks(r.id, now);
                if ("parking_space".equals(r.resourceType)) {
                    ParkingSpaceEntity sp = db.parking().findSpace(r.resourceId);
                    if (sp != null) {
                        int cas = db.parking().casSpaceStatus(sp.id, sp.status, sp.optimisticLockVersion, "available");
                        if (cas == 1) SpaceHistoryRecorder.record(db, sp.id, sp.status, "available", actor.id, "check_out", now);
                    }
                }
            }
            ReservationHistoryEntity h = new ReservationHistoryEntity();
            h.id = UUID.randomUUID().toString();
            h.reservationId = r.id; h.oldState = r.state; h.newState = newState;
            h.actorUserId = actor.id; h.createdAt = now;
            db.reservations().insertHistory(h);

            AuditLogEntity a = new AuditLogEntity();
            a.id = UUID.randomUUID().toString();
            a.entityType = "reservation"; a.entityId = r.id;
            a.actorUserId = actor.id; a.actionType = newState;
            a.beforeSummary = r.state; a.afterSummary = newState;
            a.createdAt = now;
            db.governance().insertAudit(a);

            out[0] = Result.ok(db.reservations().findById(r.id), r.id);
        });
        return out[0];
    }
}
