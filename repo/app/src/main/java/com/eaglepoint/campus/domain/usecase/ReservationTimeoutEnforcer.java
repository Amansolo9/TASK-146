package com.eaglepoint.campus.domain.usecase;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.AuditLogEntity;
import com.eaglepoint.campus.data.entity.ParkingSpaceEntity;
import com.eaglepoint.campus.data.entity.ReservationEntity;
import com.eaglepoint.campus.data.entity.ReservationHistoryEntity;

import java.util.List;
import java.util.UUID;

/** Auto-timeout after 15 minutes without check-in; catches up deterministically when triggered. */
public class ReservationTimeoutEnforcer {
    public static final long TIMEOUT_MS = 15L * 60 * 1000;
    private final AppDatabase db;
    public ReservationTimeoutEnforcer(AppDatabase db) { this.db = db; }

    public int runOnce(long now) {
        long cutoff = now - TIMEOUT_MS;
        List<ReservationEntity> stale = db.reservations().findConfirmedPastStart(cutoff);
        int timedOut = 0;
        for (ReservationEntity r : stale) {
            // Only those whose startTime <= now - 15m AND still in confirmed/rescheduled
            if (r.startTime > cutoff) continue;
            final int[] changed = {0};
            final ReservationEntity cap = r;
            db.runInTransaction(() -> {
                int rows = db.reservations().casState(cap.id, cap.state, cap.optimisticLockVersion, "timed_out", now);
                if (rows != 1) return;
                db.reservations().releaseLocks(cap.id, now);
                if ("parking_space".equals(cap.resourceType)) {
                    ParkingSpaceEntity sp = db.parking().findSpace(cap.resourceId);
                    if (sp != null) {
                        int casr = db.parking().casSpaceStatus(sp.id, sp.status, sp.optimisticLockVersion, "available");
                        if (casr == 1) SpaceHistoryRecorder.record(db, sp.id, sp.status, "available", null, "timeout", now);
                    }
                } else if (CreateReservationUseCase.isInventoryResourceType(cap.resourceType)) {
                    db.inventory().increment(cap.resourceId, now);
                } else if ("service_counter".equals(cap.resourceType)) {
                    db.inventory().decrementOccupancy(cap.resourceId, now);
                }
                ReservationHistoryEntity h = new ReservationHistoryEntity();
                h.id = UUID.randomUUID().toString();
                h.reservationId = cap.id; h.oldState = cap.state; h.newState = "timed_out";
                h.actorUserId = null; h.reason = "auto-timeout"; h.createdAt = now;
                db.reservations().insertHistory(h);

                AuditLogEntity a = new AuditLogEntity();
                a.id = UUID.randomUUID().toString();
                a.entityType = "reservation"; a.entityId = cap.id;
                a.actionType = "timed_out"; a.beforeSummary = cap.state; a.afterSummary = "timed_out";
                a.createdAt = now;
                db.governance().insertAudit(a);
                changed[0] = 1;
            });
            timedOut += changed[0];
        }
        return timedOut;
    }
}
