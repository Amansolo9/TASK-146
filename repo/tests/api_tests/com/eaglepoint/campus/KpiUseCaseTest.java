package com.eaglepoint.campus;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.ReservationEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.Result;
import com.eaglepoint.campus.domain.security.ScopePolicy;
import com.eaglepoint.campus.domain.usecase.ConfirmReservationUseCase;
import com.eaglepoint.campus.domain.usecase.CreateReservationUseCase;
import com.eaglepoint.campus.domain.usecase.KpiUseCase;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class KpiUseCaseTest {
    AppDatabase db;
    ScopePolicy scope;

    @Before public void setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase.class)
                .allowMainThreadQueries().build();
        scope = new ScopePolicy(db.users());
    }
    @After public void tearDown() { db.close(); }

    @Test public void emptyDb_producesZeroKpis() {
        KpiUseCase.Kpi k = new KpiUseCase(db).compute("school-a", 0L, Long.MAX_VALUE, 10);
        assertEquals(0, k.confirmedCount);
        assertEquals(0, k.draftCount);
        assertEquals(0.0, k.draftToConfirmedRate, 0.0001);
        assertEquals(0.0, k.avgReviewCycleMs, 0.0001);
    }

    @Test public void conversionRate_andQuota_computedCorrectly() {
        UserEntity s = TestFactory.student(db, "school-a");
        TestFactory.seedLotAndSpace(db, "school-a", "lot1", "sp1");
        TestFactory.seedLotAndSpace(db, "school-a", "lot2", "sp2");
        CreateReservationUseCase cr = new CreateReservationUseCase(db, scope);
        ConfirmReservationUseCase cf = new ConfirmReservationUseCase(db, scope);

        CreateReservationUseCase.Input inA = TestFactory.futureInput("sp1", "school-a");
        Result<ReservationEntity> r1 = cr.run(s, inA);
        cf.run(s, r1.data.confirmationToken);
        // Wait out dedup bucket (3s) before second submission for same user + resource tuple.
        try { Thread.sleep(3_100); } catch (InterruptedException ignored) {}
        CreateReservationUseCase.Input inB = TestFactory.futureInput("sp2", "school-a");
        Result<ReservationEntity> r2 = cr.run(s, inB);
        assertTrue(r1.ok && r2.ok);

        KpiUseCase.Kpi k = new KpiUseCase(db).compute("school-a", 0L, Long.MAX_VALUE, 4);
        assertEquals(1, k.confirmedCount);
        assertEquals(1, k.draftCount);
        assertEquals(0.5, k.draftToConfirmedRate, 0.0001);
        assertEquals(0.25, k.quotaUtilization, 0.0001);
    }

    @Test public void avgReviewCycle_measuresDraftToConfirmed() {
        UserEntity s = TestFactory.student(db, "school-a");
        TestFactory.seedLotAndSpace(db, "school-a", "lot1", "sp1");
        Result<ReservationEntity> r = new CreateReservationUseCase(db, scope).run(s, TestFactory.futureInput("sp1", "school-a"));
        try { Thread.sleep(25); } catch (InterruptedException ignored) {}
        new ConfirmReservationUseCase(db, scope).run(s, r.data.confirmationToken);
        KpiUseCase.Kpi k = new KpiUseCase(db).compute("school-a", 0L, Long.MAX_VALUE, 10);
        assertTrue("avgReviewCycleMs should be > 0", k.avgReviewCycleMs > 0.0);
    }
}
