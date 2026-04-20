package com.eaglepoint.campus;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.AuditLogEntity;
import com.eaglepoint.campus.data.entity.ChargebackRuleEntity;
import com.eaglepoint.campus.data.entity.ReservationEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.Result;
import com.eaglepoint.campus.domain.security.ScopePolicy;
import com.eaglepoint.campus.domain.usecase.CheckInOutUseCase;
import com.eaglepoint.campus.domain.usecase.ConfirmReservationUseCase;
import com.eaglepoint.campus.domain.usecase.CreateReservationUseCase;
import com.eaglepoint.campus.domain.usecase.ReservationTimeoutEnforcer;
import com.eaglepoint.campus.domain.usecase.WorkloadSettlementUseCase;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class SettlementTest {
    AppDatabase db;
    ScopePolicy scope;
    UserEntity student;

    @Before public void setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase.class)
                .allowMainThreadQueries().build();
        scope = new ScopePolicy(db.users());
        student = TestFactory.student(db, "school-a");
        TestFactory.seedLotAndSpace(db, "school-a", "lot1", "sp1");
        ChargebackRuleEntity cb = new ChargebackRuleEntity();
        cb.id = "default"; cb.name = "Std"; cb.freeMinutes = 30; cb.hourlyRateUsd = 2.00; cb.activeFlag = true;
        db.parking().insertChargeback(cb);
    }
    @After public void tearDown() { db.close(); }

    @Test public void checkedOut_reservation_isSettled_andMarked() {
        CreateReservationUseCase.Input in = TestFactory.futureInput("sp1", "school-a");
        in.startTime = System.currentTimeMillis() - 2 * 60 * 60_000; // 2h ago
        in.endTime = in.startTime + 90 * 60_000;                     // 90 min window
        Result<ReservationEntity> c = new CreateReservationUseCase(db, scope).run(student, in);
        assertTrue(c.ok);
        new ConfirmReservationUseCase(db, scope).run(student, c.data.confirmationToken);
        CheckInOutUseCase cio = new CheckInOutUseCase(db, scope);
        assertTrue(cio.checkIn(student, c.data.id).ok);
        assertTrue(cio.checkOut(student, c.data.id).ok);

        int settled = new WorkloadSettlementUseCase(db).runOnce();
        assertEquals(1, settled);
        ReservationEntity reloaded = db.reservations().findById(c.data.id);
        assertTrue(reloaded.settledFlag);
        assertTrue(reloaded.settledAt > 0);
        // Amount should be $2.00 for 90-30 = 60 billable mins => 1 hour at $2/hr.
        boolean hasSettleAudit = false;
        for (AuditLogEntity a : db.governance().compactible(Long.MAX_VALUE, 10_000)) {
            if ("reservation_settlement".equals(a.entityType) && c.data.id.equals(a.entityId)
                    && a.afterSummary != null && a.afterSummary.contains("amount_usd=2.00")) hasSettleAudit = true;
        }
        assertTrue("settle audit with amount expected", hasSettleAudit);
    }

    @Test public void timedOut_reservation_isSettled() {
        CreateReservationUseCase.Input in = TestFactory.futureInput("sp1", "school-a");
        in.startTime = System.currentTimeMillis() - 30 * 60_000;
        in.endTime = in.startTime + 60 * 60_000;
        Result<ReservationEntity> c = new CreateReservationUseCase(db, scope).run(student, in);
        new ConfirmReservationUseCase(db, scope).run(student, c.data.confirmationToken);
        new ReservationTimeoutEnforcer(db).runOnce(System.currentTimeMillis());
        int settled = new WorkloadSettlementUseCase(db).runOnce();
        assertEquals(1, settled);
        assertTrue(db.reservations().findById(c.data.id).settledFlag);
    }

    @Test public void confirmed_notYetTerminal_isNotSettled() {
        CreateReservationUseCase.Input in = TestFactory.futureInput("sp1", "school-a");
        Result<ReservationEntity> c = new CreateReservationUseCase(db, scope).run(student, in);
        new ConfirmReservationUseCase(db, scope).run(student, c.data.confirmationToken);
        assertEquals(0, new WorkloadSettlementUseCase(db).runOnce());
        assertFalse(db.reservations().findById(c.data.id).settledFlag);
    }

    @Test public void secondRun_doesNotReprocess() {
        CreateReservationUseCase.Input in = TestFactory.futureInput("sp1", "school-a");
        in.startTime = System.currentTimeMillis() - 90 * 60_000;
        in.endTime = in.startTime + 60 * 60_000;
        Result<ReservationEntity> c = new CreateReservationUseCase(db, scope).run(student, in);
        new ConfirmReservationUseCase(db, scope).run(student, c.data.confirmationToken);
        new ReservationTimeoutEnforcer(db).runOnce(System.currentTimeMillis());
        WorkloadSettlementUseCase settler = new WorkloadSettlementUseCase(db);
        assertEquals(1, settler.runOnce());
        assertEquals(0, settler.runOnce());
    }
}
