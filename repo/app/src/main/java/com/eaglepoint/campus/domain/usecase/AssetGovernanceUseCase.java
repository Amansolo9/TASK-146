package com.eaglepoint.campus.domain.usecase;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.AssetEntity;
import com.eaglepoint.campus.data.entity.AssetVersionEntity;
import com.eaglepoint.campus.data.entity.AuditLogEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.ErrorCodes;
import com.eaglepoint.campus.domain.Result;
import com.eaglepoint.campus.domain.security.PasswordHasher;

import java.util.*;

public class AssetGovernanceUseCase {
    private static final Map<String, Set<String>> LIFECYCLE = new HashMap<>();
    static {
        LIFECYCLE.put("draft", new HashSet<>(Arrays.asList("listed","disabled")));
        LIFECYCLE.put("listed", new HashSet<>(Arrays.asList("delisted","disabled")));
        LIFECYCLE.put("delisted", new HashSet<>(Arrays.asList("listed","disabled")));
        LIFECYCLE.put("disabled", new HashSet<>());
    }

    private final AppDatabase db;
    public AssetGovernanceUseCase(AppDatabase db) { this.db = db; }

    public Result<AssetEntity> upsert(UserEntity actor, AssetEntity input) {
        if (actor == null) return Result.err(ErrorCodes.AUTH_INVALID, "login required");
        if (input.assetTag == null || input.assetTag.isEmpty() || input.schoolId == null || input.schoolId.isEmpty()
                || input.title == null || input.title.isEmpty() || input.category == null || input.category.isEmpty())
            return Result.err(ErrorCodes.VALIDATION, "assetTag, schoolId, title, category required");
        // Scope: admin or same-school.
        if (!"ADMINISTRATOR".equals(actor.role) && (actor.schoolId == null || !actor.schoolId.equals(input.schoolId)))
            return Result.err(ErrorCodes.SCOPE_DENIED, "cross-school edit blocked");

        long now = System.currentTimeMillis();
        AssetEntity existing = (input.id != null && !input.id.isEmpty()) ? db.assets().findById(input.id) : null;
        AssetEntity byTag = db.assets().findByTagAndSchool(input.assetTag, input.schoolId);
        if (byTag != null && (existing == null || !existing.id.equals(byTag.id)))
            return Result.err(ErrorCodes.UNIQUE_VIOLATION, "assetTag+school must be unique");

        final Result<AssetEntity>[] out = new Result[1];
        db.runInTransaction(() -> {
            AssetEntity target = existing != null ? existing : new AssetEntity();
            String before = snapshot(target);
            if (existing == null) {
                target.id = UUID.randomUUID().toString();
                target.createdAt = now;
                target.versionNo = 1;
            } else {
                target.versionNo = existing.versionNo + 1;
            }
            target.assetTag = input.assetTag;
            target.schoolId = input.schoolId;
            target.title = input.title;
            target.category = input.category;
            if (input.lifecycleStatus != null && !input.lifecycleStatus.isEmpty()) target.lifecycleStatus = input.lifecycleStatus;
            target.updatedAt = now;
            String after = snapshot(target);
            target.currentSnapshotHash = PasswordHasher.sha256Hex(after);

            if (existing == null) db.assets().insert(target); else db.assets().update(target);

            AssetVersionEntity v = new AssetVersionEntity();
            v.id = UUID.randomUUID().toString();
            v.assetId = target.id;
            v.versionNo = target.versionNo;
            v.snapshotBlob = after;
            v.diffSummary = humanDiff(before, after);
            v.actorUserId = actor.id;
            v.createdAt = now;
            db.assets().insertVersion(v);

            AuditLogEntity a = new AuditLogEntity();
            a.id = UUID.randomUUID().toString();
            a.entityType = "asset"; a.entityId = target.id;
            a.actorUserId = actor.id; a.actionType = existing == null ? "create" : "update";
            a.beforeSummary = before; a.afterSummary = after;
            a.createdAt = now;
            db.governance().insertAudit(a);

            out[0] = Result.ok(target, target.id);
        });
        return out[0];
    }

    public Result<AssetEntity> transitionLifecycle(UserEntity actor, String assetId, String newStatus) {
        AssetEntity a = db.assets().findById(assetId);
        if (a == null) return Result.err(ErrorCodes.VALIDATION, "not found");
        Set<String> ok = LIFECYCLE.get(a.lifecycleStatus);
        if (ok == null || !ok.contains(newStatus))
            return Result.err(ErrorCodes.INVALID_STATE, a.lifecycleStatus + " -> " + newStatus);
        a.lifecycleStatus = newStatus;
        return upsert(actor, a);
    }

    private String snapshot(AssetEntity a) {
        if (a == null || a.id == null) return "{}";
        return "{tag=" + a.assetTag + ",school=" + a.schoolId + ",title=" + a.title +
               ",category=" + a.category + ",lifecycle=" + a.lifecycleStatus + "}";
    }

    /** Very simple human-readable diff (k=old=>new). */
    private String humanDiff(String before, String after) {
        if (before == null || "{}".equals(before)) return "created: " + after;
        if (before.equals(after)) return "no-op";
        Map<String,String> b = parse(before); Map<String,String> c = parse(after);
        StringBuilder sb = new StringBuilder();
        Set<String> keys = new TreeSet<>(); keys.addAll(b.keySet()); keys.addAll(c.keySet());
        for (String k : keys) {
            String bv = b.get(k); String cv = c.get(k);
            if (!Objects.equals(bv, cv)) sb.append(k).append(": '").append(bv).append("' -> '").append(cv).append("'; ");
        }
        return sb.toString();
    }
    private Map<String,String> parse(String s) {
        Map<String,String> m = new HashMap<>();
        if (s == null || s.length() < 2) return m;
        String body = s.substring(1, s.length()-1);
        for (String part : body.split(",")) {
            int eq = part.indexOf('=');
            if (eq > 0) m.put(part.substring(0, eq).trim(), part.substring(eq+1).trim());
        }
        return m;
    }
}
