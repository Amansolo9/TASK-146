package com.eaglepoint.campus;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.AccountBalanceEntity;
import com.eaglepoint.campus.data.entity.FreezeRecordEntity;
import com.eaglepoint.campus.data.entity.ReservationEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.ErrorCodes;
import com.eaglepoint.campus.domain.Result;
import com.eaglepoint.campus.domain.security.ScopePolicy;
import com.eaglepoint.campus.domain.usecase.CancelReservationUseCase;
import com.eaglepoint.campus.domain.usecase.ConfirmReservationUseCase;
import com.eaglepoint.campus.domain.usecase.CreateReservationUseCase;
import com.eaglepoint.campus.domain.usecase.FreezeOverrideUseCase;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class LifecycleRulesTest {
    AppDatabase db;
    ScopePolicy scope;
    UserEntity student;

    @Before public void setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase.class)
                .allowMainThreadQueries().build();
        scope = new ScopePolicy(db.users());
        student = TestFactory.student(db, "school-a");
    }
    @After public void tearDown() { db.close(); }

    @Test public void lateCancellation_deducts10Points() {
        AccountBalanceEntity b = new AccountBalanceEntity();
        b.userId = student.id; b.pointsBalance = 100; b.updatedAt = System.currentTimeMillis();
        db.governance().upsertBalance(b);

        TestFactory.seedLotAndSpace(db, "school-a", "lot1", "sp1");
        CreateReservationUseCase.Input in = TestFactory.futureInput("sp1", "school-a");
        in.startTime = System.currentTimeMillis() + 60_000;
        in.endTime = in.startTime + 3600_000;
        Result<ReservationEntity> r = new CreateReservationUseCase(db, scope).run(student, in);
        new ConfirmReservationUseCase(db, scope).run(student, r.data.confirmationToken);
        new CancelReservationUseCase(db, scope).run(student, r.data.id, "late");
        assertEquals(90, db.governance().balance(student.id).pointsBalance);
    }

    @Test public void threeBreachesIn30Days_triggers7DayFreeze() {
        for (int i = 0; i < 3; i++) {
            TestFactory.seedLotAndSpace(db, "school-a", "lot" + i, "sp" + i);
            CreateReservationUseCase.Input in = TestFactory.futureInput("sp" + i, "school-a");
            in.startTime = System.currentTimeMillis() + 60_000;
            in.endTime = in.startTime + 3600_000;
            Result<ReservationEntity> r = new CreateReservationUseCase(db, scope).run(student, in);
            new ConfirmReservationUseCase(db, scope).run(student, r.data.confirmationToken);
            new CancelReservationUseCase(db, scope).run(student, r.data.id, "late");
        }
        FreezeRecordEntity f = db.governance().activeFreeze(student.id, System.currentTimeMillis());
        assertNotNull(f);
        long durMs = f.endAt - f.startAt;
        assertEquals(7L * 24 * 60 * 60 * 1000, durMs);
    }

    @Test public void frozenUser_cannotCreate_andAdminOverrideUnblocks() {
        FreezeRecordEntity f = new FreezeRecordEntity();
        f.id = "f1"; f.userId = student.id;
        f.startAt = System.currentTimeMillis() - 1000;
        f.endAt = System.currentTimeMillis() + 7L * 24 * 60 * 60 * 1000;
        f.triggerRule = "test";
        db.governance().insertFreeze(f);

        TestFactory.seedLotAndSpace(db, "school-a", "lot1", "sp1");
        Result<ReservationEntity> r = new CreateReservationUseCase(db, scope)
                .run(student, TestFactory.futureInput("sp1", "school-a"));
        assertFalse(r.ok);
        assertEquals(ErrorCodes.RESERVATION_FROZEN_USER, r.error.code);

        UserEntity admin = TestFactory.admin(db);
        Result<Boolean> over = new FreezeOverrideUseCase(db).run(admin, student.id, "reviewed");
        assertTrue(over.ok);
        Result<ReservationEntity> r2 = new CreateReservationUseCase(db, scope)
                .run(student, TestFactory.futureInput("sp1", "school-a"));
        assertTrue(r2.ok);
    }
}
