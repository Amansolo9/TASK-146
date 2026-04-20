package com.eaglepoint.campus.domain.usecase;

import android.database.sqlite.SQLiteConstraintException;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.AuditLogEntity;
import com.eaglepoint.campus.data.entity.FreezeRecordEntity;
import com.eaglepoint.campus.data.entity.InventoryResourceEntity;
import com.eaglepoint.campus.data.entity.ServiceCounterEntity;
import com.eaglepoint.campus.data.entity.ParkingLotEntity;
import com.eaglepoint.campus.data.entity.ParkingSpaceEntity;
import com.eaglepoint.campus.data.entity.ReservationDedupKeyEntity;
import com.eaglepoint.campus.data.entity.ReservationEntity;
import com.eaglepoint.campus.data.entity.ReservationHistoryEntity;
import com.eaglepoint.campus.data.entity.ReservationLockEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.ErrorCodes;
import com.eaglepoint.campus.domain.Result;
import com.eaglepoint.campus.domain.security.ScopePolicy;

import java.util.UUID;

/**
 * Transactional reservation draft placement. Duplicate guard is enforced by a UNIQUE dedup
 * row inserted inside the same transaction as the reservation (see ReservationDedupKeyEntity).
 */
public class CreateReservationUseCase {
    /** Dedup bucket width: 3 seconds. */
    public static final long DEDUP_WINDOW_MS = 3_000L;

    private final AppDatabase db;
    private final ScopePolicy scope;

    public CreateReservationUseCase(AppDatabase db, ScopePolicy scope) { this.db = db; this.scope = scope; }

    public static class Input {
        public String reservationType;  // parking|asset|service_counter
        public String resourceType;
        public String resourceId;
        public String schoolId;
        public String departmentId;
        public String classId;
        public long startTime;
        public long endTime;
    }

    public Result<ReservationEntity> run(UserEntity actor, Input in) {
        if (actor == null) return Result.err(ErrorCodes.AUTH_INVALID, "login required");
        if (in == null || in.schoolId == null || in.reservationType == null || in.resourceType == null || in.resourceId == null)
            return Result.err(ErrorCodes.VALIDATION, "missing fields");
        if (in.startTime <= 0 || in.endTime <= in.startTime)
            return Result.err(ErrorCodes.VALIDATION, "invalid time window");
        if (!isCompatible(in.reservationType, in.resourceType))
            return Result.err(ErrorCodes.VALIDATION,
                    "incompatible reservation/resource: " + in.reservationType + "/" + in.resourceType);
        Result<Void> authz = scope.assertReservationCreate(actor, in.schoolId, in.departmentId, in.classId);
        if (!authz.ok) return Result.err(authz.error.code, authz.error.message);

        long now = System.currentTimeMillis();
        FreezeRecordEntity freeze = db.governance().activeFreeze(actor.id, now);
        if (freeze != null) return Result.err(ErrorCodes.RESERVATION_FROZEN_USER, "user under freeze");

        final ReservationEntity r = buildDraft(actor, in, now);

        final Result<ReservationEntity>[] out = new Result[1];
        try {
            db.runInTransaction(() -> {
                // Insert dedup key first — UNIQUE constraint inside the transaction is the guard.
                long bucket = now / DEDUP_WINDOW_MS;
                ReservationDedupKeyEntity k = new ReservationDedupKeyEntity();
                k.key = actor.id + "|" + in.reservationType + "|" + in.resourceType + "|" + in.resourceId + "|" + bucket;
                k.reservationId = r.id;
                k.createdAt = now;
                k.expiresAt = now + DEDUP_WINDOW_MS;
                db.reservations().insertDedupKey(k);

                if (isInventoryResourceType(r.resourceType)) {
                    InventoryResourceEntity inv = db.inventory().findInventory(r.resourceId);
                    if (inv == null) throw new StateError(ErrorCodes.VALIDATION, "inventory resource not found");
                    if (!inv.schoolId.equals(r.schoolId))
                        throw new StateError(ErrorCodes.SCOPE_DENIED, "resource outside school scope");
                    if (inv.availableStock <= 0)
                        throw new StateError(ErrorCodes.CAPACITY_FULL, "inventory exhausted");
                    int rows = db.inventory().casDecrement(inv.id, inv.optimisticLockVersion, now);
                    if (rows != 1) throw new StateError(ErrorCodes.OPTIMISTIC_LOCK, "inventory contended");
                } else if ("service_counter".equals(r.resourceType)) {
                    ServiceCounterEntity sc = db.inventory().findCounter(r.resourceId);
                    if (sc == null) throw new StateError(ErrorCodes.VALIDATION, "counter not found");
                    if (!sc.schoolId.equals(r.schoolId))
                        throw new StateError(ErrorCodes.SCOPE_DENIED, "counter outside school scope");
                    if (!"open".equals(sc.status))
                        throw new StateError(ErrorCodes.LOT_CLOSED, "counter closed");
                    if (sc.currentOccupancy >= sc.capacity)
                        throw new StateError(ErrorCodes.CAPACITY_FULL, "counter capacity reached");
                    int rows = db.inventory().casIncrementOccupancy(sc.id, sc.optimisticLockVersion, now);
                    if (rows != 1) throw new StateError(ErrorCodes.OPTIMISTIC_LOCK, "counter contended");
                } else if ("parking_space".equals(r.resourceType)) {
                    ParkingSpaceEntity space = db.parking().findSpace(r.resourceId);
                    if (space == null) throw new StateError(ErrorCodes.VALIDATION, "space not found");
                    ParkingLotEntity lot = db.parking().findLot(space.lotId);
                    if (lot == null) throw new StateError(ErrorCodes.VALIDATION, "lot missing");
                    int startMin = minutesOfDay(r.startTime), endMin = minutesOfDay(r.endTime);
                    if (startMin < lot.openTimeMin || endMin > lot.closeTimeMin)
                        throw new StateError(ErrorCodes.LOT_CLOSED, "outside lot hours");
                    int inUse = db.parking().countInUseInLot(lot.id);
                    if (lot.capacity > 0 && inUse >= lot.capacity)
                        throw new StateError(ErrorCodes.CAPACITY_FULL, "lot capacity reached");
                    int rows = db.parking().casSpaceStatus(space.id, "available", space.optimisticLockVersion, "reserved");
                    if (rows != 1) throw new StateError(ErrorCodes.OPTIMISTIC_LOCK, "space not available");
                    SpaceHistoryRecorder.record(db, space.id, "available", "reserved", actor.id, "create_reservation", now);
                }

                // Exclusive lock only for resource types that are one-to-one (parking spaces).
                // Multi-capacity resources (inventory, service counters) must not be blocked by a
                // generic held-lock check — their allocation is governed by counted capacity above.
                if (isExclusiveResourceType(r.resourceType)) {
                    int held = db.reservations().heldLockCount(r.resourceType, r.resourceId);
                    if (held > 0) throw new StateError(ErrorCodes.RESERVATION_CONFLICT, "resource locked");
                }

                db.reservations().insert(r);
                if (isExclusiveResourceType(r.resourceType)) {
                    ReservationLockEntity lock = new ReservationLockEntity();
                    lock.id = UUID.randomUUID().toString();
                    lock.reservationId = r.id;
                    lock.resourceType = r.resourceType;
                    lock.resourceId = r.resourceId;
                    lock.lockedAt = now; lock.lockStatus = "held";
                    db.reservations().insertLock(lock);
                }

                ReservationHistoryEntity h = new ReservationHistoryEntity();
                h.id = UUID.randomUUID().toString();
                h.reservationId = r.id; h.newState = "draft";
                h.actorUserId = actor.id; h.createdAt = now;
                db.reservations().insertHistory(h);

                AuditLogEntity a = new AuditLogEntity();
                a.id = UUID.randomUUID().toString();
                a.entityType = "reservation"; a.entityId = r.id;
                a.actorUserId = actor.id; a.actionType = "create";
                a.afterSummary = "draft/" + r.reservationType + "/" + r.resourceId;
                a.createdAt = now;
                db.governance().insertAudit(a);

                out[0] = Result.ok(r, r.id);
            });
        } catch (StateError se) {
            return Result.err(se.code, se.getMessage());
        } catch (SQLiteConstraintException ce) {
            return Result.err(ErrorCodes.RESERVATION_DUPLICATE, "duplicate submission within 3s");
        } catch (RuntimeException re) {
            // Room wraps constraint failures; detect by message fallback.
            Throwable cause = re.getCause();
            if (cause instanceof SQLiteConstraintException
                    || (re.getMessage() != null && re.getMessage().toLowerCase().contains("unique"))) {
                return Result.err(ErrorCodes.RESERVATION_DUPLICATE, "duplicate submission within 3s");
            }
            throw re;
        }
        return out[0];
    }

    private ReservationEntity buildDraft(UserEntity actor, Input in, long now) {
        ReservationEntity r = new ReservationEntity();
        r.id = UUID.randomUUID().toString();
        r.requesterUserId = actor.id;
        r.schoolId = in.schoolId;
        r.departmentId = in.departmentId;
        r.classId = in.classId;
        r.reservationType = in.reservationType;
        r.state = "draft";
        r.startTime = in.startTime; r.endTime = in.endTime;
        r.confirmationToken = UUID.randomUUID().toString();
        r.optimisticLockVersion = 1;
        r.createdAt = now; r.updatedAt = now;
        r.resourceType = in.resourceType; r.resourceId = in.resourceId;
        return r;
    }

    private static int minutesOfDay(long epochMs) {
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.setTimeInMillis(epochMs);
        return c.get(java.util.Calendar.HOUR_OF_DAY) * 60 + c.get(java.util.Calendar.MINUTE);
    }

    private static final java.util.Set<String> INVENTORY_TYPES = new java.util.HashSet<>(java.util.Arrays.asList(
            "asset", "textbook", "product", "property", "content_asset", "inventory"));

    public static boolean isInventoryResourceType(String resourceType) {
        return resourceType != null && INVENTORY_TYPES.contains(resourceType);
    }

    /** Exclusive = one-reservation-at-a-time resource. Parking spaces are the only such type today. */
    public static boolean isExclusiveResourceType(String resourceType) {
        return "parking_space".equals(resourceType);
    }

    public static boolean isCompatible(String reservationType, String resourceType) {
        if (reservationType == null || resourceType == null) return false;
        switch (reservationType) {
            case "parking": return "parking_space".equals(resourceType);
            case "asset": return isInventoryResourceType(resourceType);
            case "service_counter": return "service_counter".equals(resourceType);
            default: return false;
        }
    }

    private static final class StateError extends RuntimeException {
        final String code;
        StateError(String code, String msg) { super(msg); this.code = code; }
    }
}
