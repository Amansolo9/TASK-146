package com.eaglepoint.campus.domain.usecase;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.AuditLogEntity;
import com.eaglepoint.campus.data.entity.ParkingSpaceEntity;
import com.eaglepoint.campus.data.entity.SpaceStatusHistoryEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.ErrorCodes;
import com.eaglepoint.campus.domain.Result;

import java.util.*;

public class SpaceStatusUseCase {
    private static final Map<String, Set<String>> ALLOWED = new HashMap<>();
    static {
        ALLOWED.put("available", new HashSet<>(Arrays.asList("reserved","occupied","unavailable")));
        ALLOWED.put("reserved",  new HashSet<>(Arrays.asList("occupied","available","unavailable")));
        ALLOWED.put("occupied",  new HashSet<>(Arrays.asList("available","unavailable")));
        ALLOWED.put("unavailable", new HashSet<>(Collections.singletonList("available")));
    }

    private final AppDatabase db;
    public SpaceStatusUseCase(AppDatabase db) { this.db = db; }

    public Result<ParkingSpaceEntity> transition(UserEntity actor, String spaceId, String newStatus) {
        if (actor == null || !"ADMINISTRATOR".equals(actor.role))
            return Result.err(ErrorCodes.ADMIN_ONLY, "administrator required");
        ParkingSpaceEntity s = db.parking().findSpace(spaceId);
        if (s == null) return Result.err(ErrorCodes.VALIDATION, "space not found");
        Set<String> ok = ALLOWED.get(s.status);
        if (ok == null || !ok.contains(newStatus))
            return Result.err(ErrorCodes.INVALID_STATE, s.status + " -> " + newStatus);
        long now = System.currentTimeMillis();
        final Result<ParkingSpaceEntity>[] out = new Result[1];
        db.runInTransaction(() -> {
            int rows = db.parking().casSpaceStatus(s.id, s.status, s.optimisticLockVersion, newStatus);
            if (rows != 1) { out[0] = Result.err(ErrorCodes.OPTIMISTIC_LOCK, "conflict"); return; }
            SpaceStatusHistoryEntity h = new SpaceStatusHistoryEntity();
            h.id = UUID.randomUUID().toString();
            h.spaceId = s.id; h.oldStatus = s.status; h.newStatus = newStatus;
            h.operatorUserId = actor.id; h.createdAt = now;
            db.parking().insertSpaceHistory(h);

            AuditLogEntity a = new AuditLogEntity();
            a.id = UUID.randomUUID().toString();
            a.entityType = "space"; a.entityId = s.id;
            a.actorUserId = actor.id; a.actionType = "status_change";
            a.beforeSummary = s.status; a.afterSummary = newStatus;
            a.createdAt = now;
            db.governance().insertAudit(a);
            out[0] = Result.ok(db.parking().findSpace(s.id), s.id);
        });
        return out[0];
    }
}
