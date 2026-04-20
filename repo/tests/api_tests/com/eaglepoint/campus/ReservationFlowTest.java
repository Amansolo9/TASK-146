package com.eaglepoint.campus;

import android.content.Context;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.ParkingLotEntity;
import com.eaglepoint.campus.data.entity.ParkingSpaceEntity;
import com.eaglepoint.campus.data.entity.ReservationEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.Result;
import com.eaglepoint.campus.domain.security.ScopePolicy;
import com.eaglepoint.campus.domain.usecase.CancelReservationUseCase;
import com.eaglepoint.campus.domain.usecase.CheckInOutUseCase;
import com.eaglepoint.campus.domain.usecase.ConfirmReservationUseCase;
import com.eaglepoint.campus.domain.usecase.CreateReservationUseCase;
import com.eaglepoint.campus.domain.usecase.ReservationTimeoutEnforcer;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class ReservationFlowTest {
    AppDatabase db;
    ScopePolicy scope;
    UserEntity student;

    @Before public void setUp() {
        Context ctx = ApplicationProvider.getApplicationContext();
        db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase.class).allowMainThreadQueries().build();
        AppDatabase.setForTest(db);
        scope = new ScopePolicy(db.users());
        student = TestFactory.student(db, "school-a");
        TestFactory.seedLotAndSpace(db, "school-a", "lot1", "sp1");
    }

    @After public void tearDown() { db.close(); }

    @Test public void createThenConfirm_setsConfirmedAndIdempotent() {
        CreateReservationUseCase.Input in = TestFactory.futureInput("sp1", "school-a");
        Result<ReservationEntity> r = new CreateReservationUseCase(db, scope).run(student, in);
        assertTrue(r.ok);
        ConfirmReservationUseCase confirm = new ConfirmReservationUseCase(db, scope);
        Result<ReservationEntity> c = confirm.run(student, r.data.confirmationToken);
        assertTrue(c.ok); assertEquals("confirmed", c.data.state);
        Result<ReservationEntity> c2 = confirm.run(student, r.data.confirmationToken);
        assertTrue(c2.ok); assertEquals("confirmed", c2.data.state);
    }

    @Test public void duplicateWithin3Seconds_rejected_transactionSafe() {
        CreateReservationUseCase uc = new CreateReservationUseCase(db, scope);
        CreateReservationUseCase.Input in = TestFactory.futureInput("sp1", "school-a");
        assertTrue(uc.run(student, in).ok);
        Result<ReservationEntity> r2 = uc.run(student, in);
        assertFalse(r2.ok);
        assertEquals("RESERVATION_DUPLICATE", r2.error.code);
    }

    @Test public void lateCancel_penalizesAndBreaches() {
        CreateReservationUseCase.Input in = TestFactory.futureInput("sp1", "school-a");
        in.startTime = System.currentTimeMillis() + 30_000; in.endTime = in.startTime + 3600_000;
        Result<ReservationEntity> r = new CreateReservationUseCase(db, scope).run(student, in);
        assertTrue(r.ok);
        new ConfirmReservationUseCase(db, scope).run(student, r.data.confirmationToken);
        Result<ReservationEntity> cx = new CancelReservationUseCase(db, scope).run(student, r.data.id, "oops");
        assertTrue(cx.ok);
        assertEquals(1, db.governance().breachCount(student.id, 0L));
    }

    @Test public void timeoutEnforcer_releasesSpace() {
        CreateReservationUseCase.Input in = TestFactory.futureInput("sp1", "school-a");
        in.startTime = System.currentTimeMillis() - 30 * 60_000;
        in.endTime = in.startTime + 60 * 60_000;
        Result<ReservationEntity> r = new CreateReservationUseCase(db, scope).run(student, in);
        new ConfirmReservationUseCase(db, scope).run(student, r.data.confirmationToken);
        int n = new ReservationTimeoutEnforcer(db).runOnce(System.currentTimeMillis());
        assertEquals(1, n);
        assertEquals("timed_out", db.reservations().findById(r.data.id).state);
        assertEquals("available", db.parking().findSpace("sp1").status);
    }

    @Test public void checkInOut_happyPath_flipsSpaceOccupiedThenAvailable() {
        CreateReservationUseCase.Input in = TestFactory.futureInput("sp1", "school-a");
        Result<ReservationEntity> r = new CreateReservationUseCase(db, scope).run(student, in);
        new ConfirmReservationUseCase(db, scope).run(student, r.data.confirmationToken);
        CheckInOutUseCase cio = new CheckInOutUseCase(db, scope);
        assertTrue(cio.checkIn(student, r.data.id).ok);
        assertEquals("occupied", db.parking().findSpace("sp1").status);
        assertTrue(cio.checkOut(student, r.data.id).ok);
        assertEquals("available", db.parking().findSpace("sp1").status);
    }
}
