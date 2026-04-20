package com.eaglepoint.campus.ui;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.eaglepoint.campus.CampusApp;
import com.eaglepoint.campus.TestFactory;
import com.eaglepoint.campus.data.entity.ReservationEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.Result;
import com.eaglepoint.campus.domain.security.ScopePolicy;
import com.eaglepoint.campus.domain.security.Session;
import com.eaglepoint.campus.domain.usecase.CreateReservationUseCase;
import com.eaglepoint.campus.domain.usecase.ReservationQueryUseCase;
import com.eaglepoint.campus.ui.reservation.ReservationsViewModel;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

/** Direct tests of ReservationsViewModel dispatch paths (no UI). */
@RunWith(AndroidJUnit4.class)
public class ReservationsViewModelTest {
    UserEntity student;
    ScopePolicy scope;
    ReservationsViewModel vm;

    @Before public void setUp() {
        ApplicationProvider.getApplicationContext();
        CampusApp.get().db().clearAllTables();
        Session.clear();
        student = UiTestBase.loginAsStudent("school-a");
        scope = new ScopePolicy(CampusApp.get().db().users());
        TestFactory.seedLotAndSpace(CampusApp.get().db(), "school-a", "lotVM", "spVM");
        vm = new ReservationsViewModel();
    }
    @After public void tearDown() { Session.clear(); }

    @Test public void create_thenConfirm_thenCheckInOut_cycle() throws Exception {
        final CountDownLatch created = new CountDownLatch(1);
        final AtomicReference<ReservationEntity> ref = new AtomicReference<>();
        CreateReservationUseCase.Input in = TestFactory.futureInput("spVM", "school-a");
        vm.create(in, r -> { if (r.ok) ref.set(r.data); created.countDown(); });
        assertTrue("create should complete", created.await(3, TimeUnit.SECONDS));
        assertNotNull(ref.get());

        final CountDownLatch confirmed = new CountDownLatch(1);
        vm.confirm(ref.get().confirmationToken, r -> confirmed.countDown());
        assertTrue(confirmed.await(3, TimeUnit.SECONDS));
        assertEquals("confirmed", CampusApp.get().db().reservations().findById(ref.get().id).state);

        final CountDownLatch in1 = new CountDownLatch(1);
        vm.checkIn(ref.get().id, r -> in1.countDown());
        assertTrue(in1.await(3, TimeUnit.SECONDS));
        assertEquals("checked_in", CampusApp.get().db().reservations().findById(ref.get().id).state);

        final CountDownLatch out1 = new CountDownLatch(1);
        vm.checkOut(ref.get().id, r -> out1.countDown());
        assertTrue(out1.await(3, TimeUnit.SECONDS));
        assertEquals("checked_out", CampusApp.get().db().reservations().findById(ref.get().id).state);
    }

    @Test public void refresh_populatesItems() throws Exception {
        CreateReservationUseCase cr = new CreateReservationUseCase(CampusApp.get().db(), scope);
        Result<?> r = cr.run(student, TestFactory.futureInput("spVM", "school-a"));
        assertTrue(r.ok);
        final CountDownLatch latch = new CountDownLatch(1);
        final int[] observed = {-1};
        ReservationQueryUseCase.Filter f = new ReservationQueryUseCase.Filter();
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().runOnMainSync(() ->
            vm.items().observeForever(list -> {
                if (list != null && !list.isEmpty() && observed[0] < 0) {
                    observed[0] = list.size();
                    latch.countDown();
                }
            }));
        vm.refresh(f);
        assertTrue("items should be published", latch.await(3, TimeUnit.SECONDS));
        assertEquals(1, observed[0]);
    }

    @Test public void reschedule_andCancel_updateState() throws Exception {
        CreateReservationUseCase cr = new CreateReservationUseCase(CampusApp.get().db(), scope);
        Result<?> r = cr.run(student, TestFactory.futureInput("spVM", "school-a"));
        ReservationEntity res = (ReservationEntity) r.data;
        final CountDownLatch c = new CountDownLatch(1);
        vm.confirm(res.confirmationToken, x -> c.countDown());
        assertTrue(c.await(3, TimeUnit.SECONDS));

        final CountDownLatch resch = new CountDownLatch(1);
        long ns = System.currentTimeMillis() + 2 * 60 * 60_000;
        vm.reschedule(res.id, ns, ns + 3600_000, x -> resch.countDown());
        assertTrue(resch.await(3, TimeUnit.SECONDS));
        assertEquals("rescheduled", CampusApp.get().db().reservations().findById(res.id).state);

        final CountDownLatch can = new CountDownLatch(1);
        vm.cancel(res.id, "done", x -> can.countDown());
        assertTrue(can.await(3, TimeUnit.SECONDS));
        assertEquals("canceled", CampusApp.get().db().reservations().findById(res.id).state);
    }
}
