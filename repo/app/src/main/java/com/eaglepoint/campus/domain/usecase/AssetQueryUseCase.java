package com.eaglepoint.campus.domain.usecase;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.AssetEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.security.ScopePolicy;

import java.util.Collections;
import java.util.List;

public class AssetQueryUseCase {
    private final AppDatabase db;
    private final ScopePolicy scope;
    public AssetQueryUseCase(AppDatabase db, ScopePolicy scope) { this.db = db; this.scope = scope; }

    public List<AssetEntity> list(UserEntity actor, int limit, int offset) {
        if (actor == null) return Collections.emptyList();
        if (scope.isAdmin(actor)) {
            // Admin global: query the asset table directly so schools with assets but no user
            // records are still visible.
            return db.assets().pageAll(limit, offset);
        }
        return actor.schoolId == null ? Collections.emptyList() : db.assets().page(actor.schoolId, limit, offset);
    }

    /** Admin helper: list distinct schools that actually hold assets on-device. */
    public List<String> adminSchools(UserEntity actor) {
        if (actor == null || !scope.isAdmin(actor)) return Collections.emptyList();
        return db.assets().distinctSchoolIds();
    }

    public List<AssetEntity> listForSchool(UserEntity actor, String schoolId, int limit, int offset) {
        if (actor == null) return Collections.emptyList();
        if (scope.isAdmin(actor)) {
            return schoolId == null ? db.assets().pageAll(limit, offset) : db.assets().page(schoolId, limit, offset);
        }
        if (actor.schoolId == null || !actor.schoolId.equals(schoolId)) return Collections.emptyList();
        return db.assets().page(actor.schoolId, limit, offset);
    }
}
