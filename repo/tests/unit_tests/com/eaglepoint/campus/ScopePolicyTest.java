package com.eaglepoint.campus;

import com.eaglepoint.campus.data.dao.UserDao;
import com.eaglepoint.campus.data.entity.ReservationEntity;
import com.eaglepoint.campus.data.entity.UserClassAssignmentEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.ErrorCodes;
import com.eaglepoint.campus.domain.Result;
import com.eaglepoint.campus.domain.security.ScopePolicy;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

public class ScopePolicyTest {

    /** Minimal in-memory UserDao stub sufficient for ScopePolicy tests. */
    static class StubUserDao implements UserDao {
        final Map<String, List<String>> classesByUser = new HashMap<>();
        @Override public void insert(UserEntity u) {}
        @Override public void update(UserEntity u) {}
        @Override public UserEntity findByUsername(String username) { return null; }
        @Override public UserEntity findById(String id) { return null; }
        @Override public List<UserEntity> all() { return Collections.emptyList(); }
        @Override public void assignClass(UserClassAssignmentEntity a) {
            classesByUser.computeIfAbsent(a.userId, k -> new ArrayList<>()).add(a.classId);
        }
        @Override public List<String> classIdsForUser(String userId) {
            return classesByUser.getOrDefault(userId, Collections.emptyList());
        }
        @Override public void setFailedLoginCount(String id, int c) {}
        @Override public void setLastLogin(String id, long t) {}
        @Override public void setLastSensitiveReauth(String id, long t) {}
    }

    private UserEntity user(String role, String school, String dept) {
        UserEntity u = new UserEntity();
        u.id = role + "-1"; u.username = u.id; u.role = role;
        u.schoolId = school; u.departmentId = dept;
        return u;
    }

    @Test public void admin_hasGlobalScope() {
        ScopePolicy p = new ScopePolicy(new StubUserDao());
        UserEntity admin = user("ADMINISTRATOR", null, null);
        assertTrue(p.assertSchoolRead(admin, "school-x").ok);
        assertNull(p.schoolReadFilter(admin, null));
    }

    @Test public void nonAdmin_crossSchool_denied() {
        ScopePolicy p = new ScopePolicy(new StubUserDao());
        UserEntity s = user("STUDENT", "school-a", null);
        assertEquals(ErrorCodes.SCOPE_DENIED, p.assertSchoolRead(s, "school-b").error.code);
        assertEquals("school-a", p.schoolReadFilter(s, "school-b"));
    }

    @Test public void teacher_assignedClass_passes_otherwiseDenied() {
        StubUserDao dao = new StubUserDao();
        UserEntity t = user("TEACHER", "school-a", "dept");
        UserClassAssignmentEntity a = new UserClassAssignmentEntity(); a.userId = t.id; a.classId = "C1";
        dao.assignClass(a);
        ScopePolicy p = new ScopePolicy(dao);
        assertTrue(p.assertClass(t, "C1").ok);
        Result<Void> denied = p.assertClass(t, "C2");
        assertFalse(denied.ok);
        assertEquals(ErrorCodes.SCOPE_DENIED, denied.error.code);
    }

    @Test public void reservationMutation_ownerOrAdminOnly() {
        ScopePolicy p = new ScopePolicy(new StubUserDao());
        UserEntity owner = user("STUDENT", "school-a", null); owner.id = "u1";
        UserEntity other = user("STUDENT", "school-a", null); other.id = "u2";
        UserEntity admin = user("ADMINISTRATOR", null, null);
        ReservationEntity r = new ReservationEntity();
        r.id = "r1"; r.schoolId = "school-a"; r.requesterUserId = "u1"; r.state = "draft";
        assertTrue(p.assertReservationMutation(owner, r).ok);
        assertTrue(p.assertReservationMutation(admin, r).ok);
        Result<Void> denied = p.assertReservationMutation(other, r);
        assertFalse(denied.ok);
        assertEquals(ErrorCodes.SCOPE_DENIED, denied.error.code);
    }
}
