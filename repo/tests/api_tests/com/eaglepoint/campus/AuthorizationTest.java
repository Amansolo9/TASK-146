package com.eaglepoint.campus;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.ReservationEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.ErrorCodes;
import com.eaglepoint.campus.domain.Result;
import com.eaglepoint.campus.domain.security.ScopePolicy;
import com.eaglepoint.campus.domain.usecase.CancelReservationUseCase;
import com.eaglepoint.campus.domain.usecase.CheckInOutUseCase;
import com.eaglepoint.campus.domain.usecase.ConfirmReservationUseCase;
import com.eaglepoint.campus.domain.usecase.CreateReservationUseCase;
import com.eaglepoint.campus.domain.usecase.FreezeOverrideUseCase;
import com.eaglepoint.campus.domain.usecase.RescheduleReservationUseCase;
import com.eaglepoint.campus.domain.usecase.ReservationQueryUseCase;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.List;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class AuthorizationTest {
    AppDatabase db;
    ScopePolicy scope;

    @Before public void setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase.class)
                .allowMainThreadQueries().build();
        scope = new ScopePolicy(db.users());
    }
    @After public void tearDown() { db.close(); }

    @Test public void otherUser_cannotCheckIn_othersReservation() {
        UserEntity a = TestFactory.student(db, "school-a");
        UserEntity b = TestFactory.student(db, "school-a");
        TestFactory.seedLotAndSpace(db, "school-a", "lotA", "spA");

        CreateReservationUseCase cr = new CreateReservationUseCase(db, scope);
        Result<ReservationEntity> r = cr.run(a, TestFactory.futureInput("spA", "school-a"));
        assertTrue(r.ok);
        new ConfirmReservationUseCase(db, scope).run(a, r.data.confirmationToken);

        Result<ReservationEntity> denied = new CheckInOutUseCase(db, scope).checkIn(b, r.data.id);
        assertFalse(denied.ok);
        assertEquals(ErrorCodes.SCOPE_DENIED, denied.error.code);
    }

    @Test public void otherUser_cannotCancelOrReschedule_othersReservation() {
        UserEntity a = TestFactory.student(db, "school-a");
        UserEntity b = TestFactory.student(db, "school-a");
        TestFactory.seedLotAndSpace(db, "school-a", "lotA", "spB");
        Result<ReservationEntity> r = new CreateReservationUseCase(db, scope)
                .run(a, TestFactory.futureInput("spB", "school-a"));
        new ConfirmReservationUseCase(db, scope).run(a, r.data.confirmationToken);

        Result<ReservationEntity> cancel = new CancelReservationUseCase(db, scope).run(b, r.data.id, "try");
        assertFalse(cancel.ok);
        assertEquals(ErrorCodes.SCOPE_DENIED, cancel.error.code);

        Result<ReservationEntity> resch = new RescheduleReservationUseCase(db, scope)
                .run(b, r.data.id, r.data.startTime + 1000, r.data.endTime + 1000);
        assertFalse(resch.ok);
        assertEquals(ErrorCodes.SCOPE_DENIED, resch.error.code);
    }

    @Test public void crossSchool_denied_forNonAdmin() {
        UserEntity student = TestFactory.student(db, "school-a");
        TestFactory.seedLotAndSpace(db, "school-b", "lotB", "spB");
        Result<ReservationEntity> r = new CreateReservationUseCase(db, scope)
                .run(student, TestFactory.futureInput("spB", "school-b"));
        assertFalse(r.ok);
        assertEquals(ErrorCodes.SCOPE_DENIED, r.error.code);
    }

    @Test public void admin_canReserveAcrossSchools_andSeeAll() {
        UserEntity admin = TestFactory.admin(db);
        TestFactory.seedLotAndSpace(db, "school-a", "lotA", "spA");
        TestFactory.seedLotAndSpace(db, "school-b", "lotB", "spB");

        Result<ReservationEntity> ra = new CreateReservationUseCase(db, scope)
                .run(admin, TestFactory.futureInput("spA", "school-a"));
        Result<ReservationEntity> rb = new CreateReservationUseCase(db, scope)
                .run(admin, TestFactory.futureInput("spB", "school-b"));
        assertTrue(ra.ok); assertTrue(rb.ok);

        ReservationQueryUseCase q = new ReservationQueryUseCase(db, scope);
        ReservationQueryUseCase.Filter f = new ReservationQueryUseCase.Filter();
        List<ReservationEntity> all = q.list(admin, f);
        assertEquals(2, all.size());

        UserEntity student = TestFactory.student(db, "school-a");
        List<ReservationEntity> onlyMine = q.list(student, f);
        assertEquals(1, onlyMine.size());
        assertEquals("school-a", onlyMine.get(0).schoolId);
    }

    @Test public void teacher_withoutAssignedClass_cannotReserveForIt() {
        UserEntity teacher = TestFactory.teacher(db, "school-a", "dept-1");
        TestFactory.seedLotAndSpace(db, "school-a", "lotA", "spA");
        CreateReservationUseCase.Input in = TestFactory.futureInput("spA", "school-a");
        in.classId = "class-xyz";
        Result<ReservationEntity> r = new CreateReservationUseCase(db, scope).run(teacher, in);
        assertFalse(r.ok);
        assertEquals(ErrorCodes.SCOPE_DENIED, r.error.code);

        TestFactory.assignClass(db, teacher, "class-xyz");
        Result<ReservationEntity> ok = new CreateReservationUseCase(db, scope).run(teacher, in);
        assertTrue(ok.ok);
    }

    @Test public void freezeOverride_deniedForNonAdmin() {
        UserEntity student = TestFactory.student(db, "school-a");
        Result<Boolean> r = new FreezeOverrideUseCase(db).run(student, student.id, "try");
        assertFalse(r.ok);
        assertEquals(ErrorCodes.ADMIN_ONLY, r.error.code);
    }
}
