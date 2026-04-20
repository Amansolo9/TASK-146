package com.eaglepoint.campus.domain.usecase;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.ReservationEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.ErrorCodes;
import com.eaglepoint.campus.domain.Result;
import com.eaglepoint.campus.domain.security.ScopePolicy;

/**
 * Scope-checked read of a single reservation. Read-by-id must never bypass the policy layer, so
 * the UI always goes through this use case instead of DAO.findById.
 *
 * Allowed when:
 *   - actor is ADMINISTRATOR, or
 *   - actor is the requester, or
 *   - actor is same-school staff (TEACHER/COUNSELOR) — scoped reads for their school.
 * Students can only see their own reservations.
 */
public class GetReservationDetailUseCase {
    private final AppDatabase db;
    private final ScopePolicy scope;

    public GetReservationDetailUseCase(AppDatabase db, ScopePolicy scope) { this.db = db; this.scope = scope; }

    public Result<ReservationEntity> run(UserEntity actor, String reservationId) {
        if (actor == null) return Result.err(ErrorCodes.AUTH_INVALID, "login required");
        if (reservationId == null || reservationId.isEmpty())
            return Result.err(ErrorCodes.VALIDATION, "id required");
        ReservationEntity r = db.reservations().findById(reservationId);
        if (r == null) return Result.err(ErrorCodes.VALIDATION, "not found");
        if (scope.isAdmin(actor)) return Result.ok(r, r.id);
        if (actor.id.equals(r.requesterUserId)) {
            Result<Void> sr = scope.assertSchoolRead(actor, r.schoolId);
            if (!sr.ok) return Result.err(sr.error.code, sr.error.message);
            return Result.ok(r, r.id);
        }
        // Staff roles may read reservations in their school boundary; students may not.
        if ("TEACHER".equals(actor.role) || "COUNSELOR".equals(actor.role)) {
            Result<Void> sr = scope.assertSchoolRead(actor, r.schoolId);
            if (!sr.ok) return Result.err(sr.error.code, sr.error.message);
            Result<Void> dept = scope.assertDepartment(actor, r.departmentId);
            if (!dept.ok) return Result.err(dept.error.code, dept.error.message);
            return Result.ok(r, r.id);
        }
        return Result.err(ErrorCodes.SCOPE_DENIED, "object-level read denied");
    }
}
