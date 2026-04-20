package com.eaglepoint.campus;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.OperationTaskEntity;
import com.eaglepoint.campus.data.entity.PrintJobEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.ErrorCodes;
import com.eaglepoint.campus.domain.Result;
import com.eaglepoint.campus.domain.security.ScopePolicy;
import com.eaglepoint.campus.domain.usecase.OpsBoardUseCase;
import com.eaglepoint.campus.print.PrintQueueService;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

/**
 * Ops board organization-isolation coverage. Exercises both read (board()) and mutation
 * (transition()) paths so cross-school exposure regressions fail automated tests.
 */
@RunWith(AndroidJUnit4.class)
public class OpsBoardIsolationTest {
    AppDatabase db;
    UserEntity admin, studentA, studentB, teacherA;
    OpsBoardUseCase board;
    PrintQueueService pq;
    AtomicInteger enqueueCalls;

    @Before public void setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase.class)
                .allowMainThreadQueries().build();
        admin = TestFactory.admin(db);
        studentA = TestFactory.student(db, "school-a");
        studentB = TestFactory.student(db, "school-b");
        teacherA = TestFactory.teacher(db, "school-a", "dept-1");
        pq = new PrintQueueService(db, (id, t) -> new com.eaglepoint.campus.print.PrinterAdapter() {
            @Override public boolean isAvailable() { return true; }
            @Override public boolean print(byte[] payload) { return true; }
        });
        enqueueCalls = new AtomicInteger();
        board = new OpsBoardUseCase(db, new ScopePolicy(db.users()), (idem, taskId, payloadRef) -> {
            enqueueCalls.incrementAndGet();
            return pq.enqueue(idem, "printer-x", "bluetooth", payloadRef, taskId, null);
        });
    }
    @After public void tearDown() { db.close(); }

    private String seedTask(String schoolId, String departmentId) {
        Result<OperationTaskEntity> t = board.create(admin, "kitchen", 1, 1, null, "t",
                schoolId, departmentId, null);
        assertTrue(t.ok);
        return t.data.id;
    }

    // ── Read isolation ────────────────────────────────────────────────────────────

    @Test public void nonAdmin_cannotSeeOtherSchoolTasks() {
        seedTask("school-a", null);
        seedTask("school-b", null);
        List<OperationTaskEntity> visibleToB = board.board(studentB);
        for (OperationTaskEntity t : visibleToB) assertEquals("school-b", t.schoolId);
        assertEquals(1, visibleToB.size());
    }

    @Test public void admin_seesTasksAcrossSchools() {
        seedTask("school-a", null);
        seedTask("school-b", null);
        List<OperationTaskEntity> all = board.board(admin);
        assertEquals(2, all.size());
    }

    @Test public void nullActor_seesNothing() {
        seedTask("school-a", null);
        assertTrue(board.board(null).isEmpty());
    }

    // ── Mutation isolation ────────────────────────────────────────────────────────

    @Test public void nonAdmin_cannotTransitionOtherSchoolTaskById() {
        String id = seedTask("school-b", null);
        Result<OperationTaskEntity> r = board.transition(studentA, id, "hold");
        assertFalse(r.ok);
        assertEquals(ErrorCodes.SCOPE_DENIED, r.error.code);
        // State unchanged.
        assertEquals("queued", db.ops().findById(id).state);
    }

    @Test public void unauthorizedTransition_doesNotEnqueuePrint() {
        String id = seedTask("school-b", null);
        int before = enqueueCalls.get();
        Result<OperationTaskEntity> r = board.transition(studentA, id, "fire");
        assertFalse(r.ok);
        assertEquals(before, enqueueCalls.get());
        assertNull(db.printing().findByIdemKey("task:" + id + ":fire"));
    }

    @Test public void adminCanTransitionTasksAcrossSchools() {
        String id = seedTask("school-b", null);
        Result<OperationTaskEntity> r = board.transition(admin, id, "fire");
        assertTrue(r.ok);
        PrintJobEntity j = db.printing().findByIdemKey("task:" + id + ":fire");
        assertNotNull(j);
    }

    @Test public void authorizedInScopeUser_canTransition() {
        String id = seedTask("school-a", null);
        Result<OperationTaskEntity> r = board.transition(studentA, id, "hold");
        assertTrue(r.ok);
        assertEquals("hold", db.ops().findById(id).state);
    }

    // ── Department/class read isolation ───────────────────────────────────────────

    @Test public void nonAdmin_cannotReadOtherDepartmentTasks() {
        // Two tasks in same school, different departments.
        seedTask("school-a", "dept-1");
        seedTask("school-a", "dept-other");
        List<OperationTaskEntity> visibleToTeacherA = board.board(teacherA);
        for (OperationTaskEntity t : visibleToTeacherA) {
            assertTrue("cross-department row leaked: " + t.departmentId,
                    t.departmentId == null || "dept-1".equals(t.departmentId));
        }
        assertEquals(1, visibleToTeacherA.size());
    }

    @Test public void departmentReadFilter_stillIncludesUnscopedTasks() {
        // A task in the same school with no department should remain visible (matches
        // ScopePolicy.assertDepartment's null passthrough).
        seedTask("school-a", null);
        seedTask("school-a", "dept-other");
        List<OperationTaskEntity> visible = board.board(teacherA);
        assertEquals(1, visible.size());
        assertNull(visible.get(0).departmentId);
    }

    @Test public void teacher_cannotReadUnassignedClassTasks() {
        // Seed two class-scoped tasks in the teacher's department; teacher is only
        // assigned to class-assigned.
        Result<OperationTaskEntity> assigned = board.create(admin, "kitchen", 1, 1, null, "assigned",
                "school-a", "dept-1", "class-assigned");
        Result<OperationTaskEntity> other = board.create(admin, "kitchen", 1, 2, null, "other",
                "school-a", "dept-1", "class-other");
        assertTrue(assigned.ok); assertTrue(other.ok);
        TestFactory.assignClass(db, teacherA, "class-assigned");

        List<OperationTaskEntity> visible = board.board(teacherA);
        boolean sawAssigned = false;
        for (OperationTaskEntity t : visible) {
            assertNotEquals("teacher must not read unassigned-class task", "class-other", t.classId);
            if ("class-assigned".equals(t.classId)) sawAssigned = true;
        }
        assertTrue(sawAssigned);
    }

    @Test public void department_nonMatchingIsBlocked() {
        String id = seedTask("school-a", "dept-other");
        Result<OperationTaskEntity> r = board.transition(teacherA, id, "hold");
        assertFalse(r.ok);
        assertEquals(ErrorCodes.SCOPE_DENIED, r.error.code);
    }

    // ── Creation propagation ──────────────────────────────────────────────────────

    @Test public void create_populatesOrgOwnershipFields() {
        Result<OperationTaskEntity> t = board.create(admin, "kitchen", 1, 1, null, "x",
                "school-a", "dept-1", "class-7");
        assertTrue(t.ok);
        OperationTaskEntity stored = db.ops().findById(t.data.id);
        assertEquals("school-a", stored.schoolId);
        assertEquals("dept-1", stored.departmentId);
        assertEquals("class-7", stored.classId);
    }

    @Test public void create_requiresSchoolId() {
        Result<OperationTaskEntity> t = board.create(admin, "kitchen", 1, 1, null, "x",
                null, null, null);
        assertFalse(t.ok);
        assertEquals(ErrorCodes.VALIDATION, t.error.code);
    }

    @Test public void create_nonAdminCannotCrossSchool() {
        Result<OperationTaskEntity> t = board.create(studentA, "kitchen", 1, 1, null, "x",
                "school-b", null, null);
        assertFalse(t.ok);
        assertEquals(ErrorCodes.SCOPE_DENIED, t.error.code);
    }

    @Test public void transitionByOutOfScope_preservesState_andEnqueuesNoPrint() {
        String id = seedTask("school-a", null);
        // queued -> fire by an out-of-scope actor must fail without side effects.
        int before = enqueueCalls.get();
        Result<OperationTaskEntity> r = board.transition(studentB, id, "fire");
        assertFalse(r.ok);
        assertEquals(before, enqueueCalls.get());
        assertEquals("queued", db.ops().findById(id).state);
    }
}
