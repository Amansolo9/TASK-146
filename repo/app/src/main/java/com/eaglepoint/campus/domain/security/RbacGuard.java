package com.eaglepoint.campus.domain.security;

import com.eaglepoint.campus.data.dao.UserDao;
import com.eaglepoint.campus.data.entity.UserEntity;

import java.util.List;

/**
 * Enforces role and organization boundaries per PRD §7, §11.
 *
 * Rules:
 *  - Admin has global on-device scope.
 *  - Non-admins are bounded by schoolId (required) and may be bounded by departmentId.
 *  - Teachers reserving for a class must be assigned to that class.
 */
public final class RbacGuard {
    private final UserDao users;
    public RbacGuard(UserDao users) { this.users = users; }

    public boolean sameSchool(UserEntity actor, String schoolId) {
        if (actor == null) return false;
        if ("ADMINISTRATOR".equals(actor.role)) return true;
        return actor.schoolId != null && actor.schoolId.equals(schoolId);
    }

    public boolean sameDepartment(UserEntity actor, String departmentId) {
        if (actor == null) return false;
        if ("ADMINISTRATOR".equals(actor.role)) return true;
        if (departmentId == null) return true;
        return departmentId.equals(actor.departmentId);
    }

    public boolean canReserveForClass(UserEntity actor, String classId) {
        if (actor == null) return false;
        if ("ADMINISTRATOR".equals(actor.role)) return true;
        if (classId == null) return true;
        if ("TEACHER".equals(actor.role)) {
            List<String> assigned = users.classIdsForUser(actor.id);
            return assigned != null && assigned.contains(classId);
        }
        // Students/counselors: bounded by school; per-class not required unless class is set.
        return true;
    }

    public boolean requireAdmin(UserEntity actor) {
        return actor != null && "ADMINISTRATOR".equals(actor.role);
    }
}
