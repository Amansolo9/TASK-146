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
import com.eaglepoint.campus.domain.usecase.ConfirmReservationUseCase;
import com.eaglepoint.campus.domain.usecase.CreateReservationUseCase;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class ConcurrencyTest {
    AppDatabase db;
    ScopePolicy scope;
    UserEntity student;

    @Before public void setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase.class)
                .build();
        scope = new ScopePolicy(db.users());
        student = TestFactory.student(db, "school-a");
        TestFactory.seedLotAndSpace(db, "school-a", "lot1", "sp1");
    }
    @After public void tearDown() { db.close(); }

    @Test public void concurrentDuplicateSubmissions_atMostOneWins() throws Exception {
        CreateReservationUseCase uc = new CreateReservationUseCase(db, scope);
        final CreateReservationUseCase.Input in = TestFactory.futureInput("sp1", "school-a");
        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        java.util.List<Future<Result<ReservationEntity>>> futures = new java.util.ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit((Callable<Result<ReservationEntity>>) () -> uc.run(student, in)));
        }
        AtomicInteger oks = new AtomicInteger(), dupes = new AtomicInteger();
        for (Future<Result<ReservationEntity>> f : futures) {
            Result<ReservationEntity> r = f.get();
            if (r.ok) oks.incrementAndGet();
            else if (ErrorCodes.RESERVATION_DUPLICATE.equals(r.error.code)) dupes.incrementAndGet();
        }
        pool.shutdown();
        assertEquals("exactly one submission should win", 1, oks.get());
        assertTrue("other attempts must be blocked by the dedup guard", dupes.get() >= 1);
    }

    @Test public void concurrentConfirm_idempotent_oneWinsRestSeeConfirmed() throws Exception {
        CreateReservationUseCase cr = new CreateReservationUseCase(db, scope);
        Result<ReservationEntity> created = cr.run(student, TestFactory.futureInput("sp1", "school-a"));
        assertTrue(created.ok);
        String token = created.data.confirmationToken;
        ConfirmReservationUseCase confirm = new ConfirmReservationUseCase(db, scope);

        int threads = 6;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        java.util.List<Future<Result<ReservationEntity>>> futures = new java.util.ArrayList<>();
        for (int i = 0; i < threads; i++) futures.add(pool.submit(() -> confirm.run(student, token)));
        int confirmed = 0;
        for (Future<Result<ReservationEntity>> f : futures) {
            Result<ReservationEntity> r = f.get();
            if (r.ok && "confirmed".equals(r.data.state)) confirmed++;
        }
        pool.shutdown();
        assertEquals("all confirms must converge to confirmed (idempotent)", threads, confirmed);
    }
}
