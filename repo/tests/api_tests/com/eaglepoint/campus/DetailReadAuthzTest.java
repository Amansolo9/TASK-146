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
import com.eaglepoint.campus.domain.usecase.CreateReservationUseCase;
import com.eaglepoint.campus.domain.usecase.GetReservationDetailUseCase;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class DetailReadAuthzTest {
    AppDatabase db;
    ScopePolicy scope;

    @Before public void setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase.class)
                .allowMainThreadQueries().build();
        scope = new ScopePolicy(db.users());
    }
    @After public void tearDown() { db.close(); }

    @Test public void otherStudent_cannotReadForeignReservation() {
        UserEntity owner = TestFactory.student(db, "school-a");
        UserEntity intruder = TestFactory.student(db, "school-a");
        TestFactory.seedLotAndSpace(db, "school-a", "lotA", "spA");
        Result<ReservationEntity> r = new CreateReservationUseCase(db, scope)
                .run(owner, TestFactory.futureInput("spA", "school-a"));
        assertTrue(r.ok);
        Result<ReservationEntity> denied = new GetReservationDetailUseCase(db, scope).run(intruder, r.data.id);
        assertFalse(denied.ok);
        assertEquals(ErrorCodes.SCOPE_DENIED, denied.error.code);
    }

    @Test public void crossSchoolStudent_cannotReadDetail() {
        UserEntity owner = TestFactory.student(db, "school-a");
        UserEntity other = TestFactory.student(db, "school-b");
        TestFactory.seedLotAndSpace(db, "school-a", "lotA", "spA");
        Result<ReservationEntity> r = new CreateReservationUseCase(db, scope)
                .run(owner, TestFactory.futureInput("spA", "school-a"));
        Result<ReservationEntity> denied = new GetReservationDetailUseCase(db, scope).run(other, r.data.id);
        assertFalse(denied.ok);
        assertEquals(ErrorCodes.SCOPE_DENIED, denied.error.code);
    }

    @Test public void admin_canReadAnyReservationDetail() {
        UserEntity owner = TestFactory.student(db, "school-a");
        UserEntity admin = TestFactory.admin(db);
        TestFactory.seedLotAndSpace(db, "school-a", "lotA", "spA");
        Result<ReservationEntity> r = new CreateReservationUseCase(db, scope)
                .run(owner, TestFactory.futureInput("spA", "school-a"));
        Result<ReservationEntity> ok = new GetReservationDetailUseCase(db, scope).run(admin, r.data.id);
        assertTrue(ok.ok);
        assertEquals(r.data.id, ok.data.id);
    }

    @Test public void teacher_sameSchool_canReadOthersReservation() {
        UserEntity owner = TestFactory.student(db, "school-a");
        UserEntity teacher = TestFactory.teacher(db, "school-a", null);
        TestFactory.seedLotAndSpace(db, "school-a", "lotA", "spA");
        Result<ReservationEntity> r = new CreateReservationUseCase(db, scope)
                .run(owner, TestFactory.futureInput("spA", "school-a"));
        Result<ReservationEntity> ok = new GetReservationDetailUseCase(db, scope).run(teacher, r.data.id);
        assertTrue(ok.ok);
    }
}
