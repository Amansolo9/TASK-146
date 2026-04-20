package com.eaglepoint.campus;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.AccountBalanceEntity;
import com.eaglepoint.campus.data.entity.ReservationEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.Result;
import com.eaglepoint.campus.domain.security.ScopePolicy;
import com.eaglepoint.campus.domain.usecase.CancelReservationUseCase;
import com.eaglepoint.campus.domain.usecase.ConfirmReservationUseCase;
import com.eaglepoint.campus.domain.usecase.CreateReservationUseCase;
import com.eaglepoint.campus.domain.usecase.RescheduleReservationUseCase;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class RescheduleLateCancelTest {
    AppDatabase db;
    ScopePolicy scope;
    UserEntity student;

    @Before public void setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase.class)
                .allowMainThreadQueries().build();
        scope = new ScopePolicy(db.users());
        student = TestFactory.student(db, "school-a");
        TestFactory.seedLotAndSpace(db, "school-a", "lot1", "sp1");
        AccountBalanceEntity b = new AccountBalanceEntity();
        b.userId = student.id; b.pointsBalance = 100; b.updatedAt = System.currentTimeMillis();
        db.governance().upsertBalance(b);
    }
    @After public void tearDown() { db.close(); }

    @Test public void rescheduledThenLateCancel_stillPenalizedAndBreaches() {
        CreateReservationUseCase.Input in = TestFactory.futureInput("sp1", "school-a");
        in.startTime = System.currentTimeMillis() + 60_000;
        in.endTime = in.startTime + 3600_000;
        Result<ReservationEntity> r = new CreateReservationUseCase(db, scope).run(student, in);
        new ConfirmReservationUseCase(db, scope).run(student, r.data.confirmationToken);
        // Move start slightly inside late window by rescheduling.
        long ns = System.currentTimeMillis() + 30_000;
        assertTrue(new RescheduleReservationUseCase(db, scope).run(student, r.data.id, ns, ns + 3600_000).ok);
        assertEquals("rescheduled", db.reservations().findById(r.data.id).state);

        assertTrue(new CancelReservationUseCase(db, scope).run(student, r.data.id, "late").ok);
        assertEquals(90, db.governance().balance(student.id).pointsBalance);
        assertEquals(1, db.governance().breachCount(student.id, 0L));
    }

    @Test public void earlyCancelOnRescheduled_noPenalty() {
        CreateReservationUseCase.Input in = TestFactory.futureInput("sp1", "school-a");
        in.startTime = System.currentTimeMillis() + 6 * 60 * 60_000; // far in future
        in.endTime = in.startTime + 3600_000;
        Result<ReservationEntity> r = new CreateReservationUseCase(db, scope).run(student, in);
        new ConfirmReservationUseCase(db, scope).run(student, r.data.confirmationToken);
        long ns = System.currentTimeMillis() + 8 * 60 * 60_000;
        new RescheduleReservationUseCase(db, scope).run(student, r.data.id, ns, ns + 3600_000);
        assertTrue(new CancelReservationUseCase(db, scope).run(student, r.data.id, "early").ok);
        assertEquals(100, db.governance().balance(student.id).pointsBalance);
        assertEquals(0, db.governance().breachCount(student.id, 0L));
    }
}
