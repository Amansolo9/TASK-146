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

/** Idempotent confirm via unique token. Authorization centralized in ScopePolicy. */
public class ConfirmReservationUseCase {
    private final AppDatabase db;
    private final ScopePolicy scope;
    public ConfirmReservationUseCase(AppDatabase db, ScopePolicy scope) { this.db = db; this.scope = scope; }

    public Result<ReservationEntity> run(UserEntity actor, String confirmationToken) {
        if (confirmationToken == null) return Result.err(ErrorCodes.VALIDATION, "token required");
        ReservationEntity r = db.reservations().findByToken(confirmationToken);
        if (r == null) return Result.err(ErrorCodes.VALIDATION, "unknown token");
        Result<Void> authz = scope.assertReservationMutation(actor, r);
        if (!authz.ok) return Result.err(authz.error.code, authz.error.message);
        // Idempotent: already confirmed returns ok.
        if ("confirmed".equals(r.state)) return Result.ok(r, r.id);
        if (!"draft".equals(r.state)) return Result.err(ErrorCodes.INVALID_STATE, "not confirmable: " + r.state);

        long now = System.currentTimeMillis();
        final Result<ReservationEntity>[] out = new Result[1];
        db.runInTransaction(() -> {
            int rows = db.reservations().casState(r.id, "draft", r.optimisticLockVersion, "confirmed", now);
            if (rows != 1) {
                ReservationEntity reloaded = db.reservations().findById(r.id);
                if (reloaded != null && "confirmed".equals(reloaded.state)) { out[0] = Result.ok(reloaded, reloaded.id); return; }
                out[0] = Result.err(ErrorCodes.OPTIMISTIC_LOCK, "state changed"); return;
            }
            ReservationHistoryEntity h = new ReservationHistoryEntity();
            h.id = UUID.randomUUID().toString();
            h.reservationId = r.id; h.oldState = "draft"; h.newState = "confirmed";
            h.actorUserId = actor.id; h.createdAt = now;
            db.reservations().insertHistory(h);

            AuditLogEntity a = new AuditLogEntity();
            a.id = UUID.randomUUID().toString();
            a.entityType = "reservation"; a.entityId = r.id;
            a.actorUserId = actor.id; a.actionType = "confirm";
            a.beforeSummary = "draft"; a.afterSummary = "confirmed";
            a.createdAt = now;
            db.governance().insertAudit(a);

            out[0] = Result.ok(db.reservations().findById(r.id), r.id);
        });
        return out[0];
    }
}
