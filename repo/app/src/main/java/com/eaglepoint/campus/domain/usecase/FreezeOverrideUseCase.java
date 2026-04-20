package com.eaglepoint.campus.domain.usecase;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.AuditLogEntity;
import com.eaglepoint.campus.data.entity.FreezeRecordEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.ErrorCodes;
import com.eaglepoint.campus.domain.Result;

import java.util.UUID;

public class FreezeOverrideUseCase {
    private final AppDatabase db;
    public FreezeOverrideUseCase(AppDatabase db) { this.db = db; }

    public Result<Boolean> run(UserEntity admin, String userId, String reason) {
        if (admin == null || !"ADMINISTRATOR".equals(admin.role))
            return Result.err(ErrorCodes.ADMIN_ONLY, "administrator required");
        if (reason == null || reason.trim().isEmpty())
            return Result.err(ErrorCodes.VALIDATION, "override reason required");
        long now = System.currentTimeMillis();
        FreezeRecordEntity f = db.governance().activeFreeze(userId, now);
        if (f == null) return Result.err(ErrorCodes.VALIDATION, "no active freeze");
        f.overriddenBy = admin.id;
        f.overrideReason = reason;
        db.governance().updateFreeze(f);

        AuditLogEntity a = new AuditLogEntity();
        a.id = UUID.randomUUID().toString();
        a.entityType = "freeze"; a.entityId = f.id;
        a.actorUserId = admin.id; a.actionType = "override";
        a.beforeSummary = f.triggerRule; a.afterSummary = reason;
        a.createdAt = now;
        db.governance().insertAudit(a);
        return Result.ok(true);
    }
}
