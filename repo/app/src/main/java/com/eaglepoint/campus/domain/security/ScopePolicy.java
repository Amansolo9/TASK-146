package com.eaglepoint.campus.domain.security;

import com.eaglepoint.campus.data.dao.UserDao;
import com.eaglepoint.campus.data.entity.ReservationEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.ErrorCodes;
import com.eaglepoint.campus.domain.Result;

import java.util.List;

/**
 * Single source of truth for authorization and organization-scope decisions.
 *
 * Rules:
 *  - ADMINISTRATOR = global on-device scope (all schools) for reads and mutations.
 *  - Non-admin reads/writes are bounded by schoolId and, where applicable, departmentId.
 *  - TEACHER mutations targeting a class must match user_class_assignments.
 *  - Mutations on a reservation are limited to the requester unless actor is ADMINISTRATOR
 *    (operator roles may be extended here without touching call sites).
 *
 * All check methods return a typed Result<Void> so call sites compose uniformly.
 */
public final class ScopePolicy {
    private final UserDao users;
    public ScopePolicy(UserDao users) { this.users = users; }

    public boolean isAdmin(UserEntity u) { return u != null && "ADMINISTRATOR".equals(u.role); }

    /** School visibility: admin sees all; others must match their schoolId. */
    public Result<Void> assertSchoolRead(UserEntity actor, String schoolId) {
        if (actor == null) return Result.err(ErrorCodes.AUTH_INVALID, "login required");
        if (isAdmin(actor)) return Result.ok(null);
        if (actor.schoolId == null) return Result.err(ErrorCodes.SCOPE_DENIED, "no school scope on actor");
        if (schoolId == null || !schoolId.equals(actor.schoolId))
            return Result.err(ErrorCodes.SCOPE_DENIED, "cross-school read blocked");
        return Result.ok(null);
    }

    /**
     * Returns the schoolId filter a query should apply for this actor:
     * null  => no filter (admin, or caller supplied no preference) — query returns all rows the DAO allows.
     * str   => force that schoolId in the query.
     */
    public String schoolReadFilter(UserEntity actor, String requestedSchool) {
        if (isAdmin(actor)) return requestedSchool; // admin may optionally narrow
        return actor == null ? null : actor.schoolId;
    }

    public Result<Void> assertDepartment(UserEntity actor, String departmentId) {
        if (isAdmin(actor)) return Result.ok(null);
        if (departmentId == null) return Result.ok(null);
        if (actor == null || !departmentId.equals(actor.departmentId))
            return Result.err(ErrorCodes.SCOPE_DENIED, "cross-department blocked");
        return Result.ok(null);
    }

    /** Teacher may only reserve for classes they are assigned to. */
    public Result<Void> assertClass(UserEntity actor, String classId) {
        if (isAdmin(actor) || classId == null) return Result.ok(null);
        if ("TEACHER".equals(actor.role)) {
            List<String> mine = users.classIdsForUser(actor.id);
            if (mine == null || !mine.contains(classId))
                return Result.err(ErrorCodes.SCOPE_DENIED, "class not assigned to teacher");
        }
        return Result.ok(null);
    }

    public Result<Void> assertAdmin(UserEntity actor) {
        if (!isAdmin(actor)) return Result.err(ErrorCodes.ADMIN_ONLY, "administrator required");
        return Result.ok(null);
    }

    /**
     * Object-level authorization for reservation mutations (confirm, cancel, reschedule, checkin, checkout).
     * Allowed when actor is admin OR the original requester. School scope is also enforced for non-admin.
     */
    public Result<Void> assertReservationMutation(UserEntity actor, ReservationEntity r) {
        if (actor == null) return Result.err(ErrorCodes.AUTH_INVALID, "login required");
        if (r == null) return Result.err(ErrorCodes.VALIDATION, "reservation not found");
        if (isAdmin(actor)) return Result.ok(null);
        if (actor.schoolId == null || !actor.schoolId.equals(r.schoolId))
            return Result.err(ErrorCodes.SCOPE_DENIED, "cross-school mutation blocked");
        if (!actor.id.equals(r.requesterUserId))
            return Result.err(ErrorCodes.SCOPE_DENIED, "object-level authorization: not owner");
        return Result.ok(null);
    }

    /** Full create-side check for reservation scope. */
    public Result<Void> assertReservationCreate(UserEntity actor, String schoolId, String departmentId, String classId) {
        Result<Void> a = assertSchoolRead(actor, schoolId); if (!a.ok) return a;
        Result<Void> b = assertDepartment(actor, departmentId); if (!b.ok) return b;
        return assertClass(actor, classId);
    }
}
