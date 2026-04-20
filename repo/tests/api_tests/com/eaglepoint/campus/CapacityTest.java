package com.eaglepoint.campus;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.AssetEntity;
import com.eaglepoint.campus.data.entity.InventoryResourceEntity;
import com.eaglepoint.campus.data.entity.ReservationEntity;
import com.eaglepoint.campus.data.entity.ServiceCounterEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.ErrorCodes;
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

import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class CapacityTest {
    AppDatabase db;
    ScopePolicy scope;

    @Before public void setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase.class)
                .build();
        scope = new ScopePolicy(db.users());
    }
    @After public void tearDown() { db.close(); }

    private InventoryResourceEntity seedInventory(String school, String assetId, int stock) {
        AssetEntity a = new AssetEntity();
        a.id = assetId; a.assetTag = assetId; a.schoolId = school; a.title = "Book " + assetId;
        a.category = "textbook"; a.lifecycleStatus = "listed"; a.versionNo = 1;
        db.assets().insert(a);

        InventoryResourceEntity inv = new InventoryResourceEntity();
        inv.id = UUID.randomUUID().toString();
        inv.assetId = assetId; inv.schoolId = school;
        inv.totalStock = stock; inv.availableStock = stock;
        inv.optimisticLockVersion = 1;
        inv.createdAt = inv.updatedAt = System.currentTimeMillis();
        db.inventory().insertInventory(inv);
        return inv;
    }

    private ServiceCounterEntity seedCounter(String school, String code, int capacity) {
        ServiceCounterEntity c = new ServiceCounterEntity();
        c.id = UUID.randomUUID().toString();
        c.code = code; c.schoolId = school; c.name = code; c.status = "open";
        c.capacity = capacity; c.currentOccupancy = 0;
        c.optimisticLockVersion = 1;
        c.createdAt = c.updatedAt = System.currentTimeMillis();
        db.inventory().insertCounter(c);
        return c;
    }

    private CreateReservationUseCase.Input inventoryInput(String resourceId, String school) {
        CreateReservationUseCase.Input in = new CreateReservationUseCase.Input();
        in.reservationType = "asset"; in.resourceType = "asset";
        in.resourceId = resourceId; in.schoolId = school;
        in.startTime = System.currentTimeMillis() + 3600_000;
        in.endTime = in.startTime + 3600_000;
        return in;
    }

    private CreateReservationUseCase.Input counterInput(String resourceId, String school) {
        CreateReservationUseCase.Input in = new CreateReservationUseCase.Input();
        in.reservationType = "service_counter"; in.resourceType = "service_counter";
        in.resourceId = resourceId; in.schoolId = school;
        in.startTime = System.currentTimeMillis() + 3600_000;
        in.endTime = in.startTime + 3600_000;
        return in;
    }

    @Test public void inventory_capacity3_allowsThreeDistinctReservations() {
        UserEntity u1 = TestFactory.student(db, "school-a");
        UserEntity u2 = TestFactory.student(db, "school-a");
        UserEntity u3 = TestFactory.student(db, "school-a");
        InventoryResourceEntity inv = seedInventory("school-a", "asset-1", 3);
        CreateReservationUseCase uc = new CreateReservationUseCase(db, scope);
        assertTrue(uc.run(u1, inventoryInput(inv.id, "school-a")).ok);
        assertTrue(uc.run(u2, inventoryInput(inv.id, "school-a")).ok);
        assertTrue(uc.run(u3, inventoryInput(inv.id, "school-a")).ok);
        assertEquals(0, db.inventory().findInventory(inv.id).availableStock);
    }

    @Test public void inventory_exhausted_rejectsFurtherReservations() {
        UserEntity u = TestFactory.student(db, "school-a");
        InventoryResourceEntity inv = seedInventory("school-a", "asset-2", 1);
        CreateReservationUseCase uc = new CreateReservationUseCase(db, scope);
        assertTrue(uc.run(u, inventoryInput(inv.id, "school-a")).ok);
        UserEntity u2 = TestFactory.student(db, "school-a");
        Result<ReservationEntity> second = uc.run(u2, inventoryInput(inv.id, "school-a"));
        assertFalse(second.ok);
        assertEquals(ErrorCodes.CAPACITY_FULL, second.error.code);
    }

    @Test public void inventory_cancel_restoresStock() {
        UserEntity u = TestFactory.student(db, "school-a");
        InventoryResourceEntity inv = seedInventory("school-a", "asset-3", 1);
        CreateReservationUseCase uc = new CreateReservationUseCase(db, scope);
        Result<ReservationEntity> r = uc.run(u, inventoryInput(inv.id, "school-a"));
        assertTrue(r.ok);
        assertEquals(0, db.inventory().findInventory(inv.id).availableStock);
        assertTrue(new CancelReservationUseCase(db, scope).run(u, r.data.id, "changed-mind").ok);
        assertEquals(1, db.inventory().findInventory(inv.id).availableStock);
    }

    @Test public void counter_capacity2_allowsTwo_blocksThird_checkoutReleases() {
        UserEntity u1 = TestFactory.student(db, "school-a");
        UserEntity u2 = TestFactory.student(db, "school-a");
        UserEntity u3 = TestFactory.student(db, "school-a");
        ServiceCounterEntity sc = seedCounter("school-a", "C1", 2);
        CreateReservationUseCase uc = new CreateReservationUseCase(db, scope);
        Result<ReservationEntity> r1 = uc.run(u1, counterInput(sc.id, "school-a"));
        Result<ReservationEntity> r2 = uc.run(u2, counterInput(sc.id, "school-a"));
        assertTrue(r1.ok); assertTrue(r2.ok);
        Result<ReservationEntity> r3 = uc.run(u3, counterInput(sc.id, "school-a"));
        assertFalse(r3.ok);
        assertEquals(ErrorCodes.CAPACITY_FULL, r3.error.code);
        assertTrue(new CancelReservationUseCase(db, scope).run(u1, r1.data.id, "done").ok);
        Result<ReservationEntity> r4 = uc.run(u3, counterInput(sc.id, "school-a"));
        assertTrue(r4.ok);
    }

    @Test public void concurrent_inventory_atMostCapacityWinners() throws Exception {
        InventoryResourceEntity inv = seedInventory("school-a", "asset-conc", 3);
        CreateReservationUseCase uc = new CreateReservationUseCase(db, scope);
        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        java.util.List<Future<Result<ReservationEntity>>> fs = new java.util.ArrayList<>();
        for (int i = 0; i < threads; i++) {
            UserEntity u = TestFactory.student(db, "school-a");
            fs.add(pool.submit((Callable<Result<ReservationEntity>>) () -> uc.run(u, inventoryInput(inv.id, "school-a"))));
        }
        AtomicInteger wins = new AtomicInteger(), rejects = new AtomicInteger();
        for (Future<Result<ReservationEntity>> f : fs) {
            Result<ReservationEntity> r = f.get();
            if (r.ok) wins.incrementAndGet(); else rejects.incrementAndGet();
        }
        pool.shutdown();
        assertTrue("no more than capacity winners", wins.get() <= 3);
        assertEquals(8, wins.get() + rejects.get());
        assertEquals(3 - wins.get(), db.inventory().findInventory(inv.id).availableStock);
    }

    @Test public void parking_remainsExclusive() {
        UserEntity u1 = TestFactory.student(db, "school-a");
        UserEntity u2 = TestFactory.student(db, "school-a");
        TestFactory.seedLotAndSpace(db, "school-a", "lot1", "sp1");
        CreateReservationUseCase uc = new CreateReservationUseCase(db, scope);
        assertTrue(uc.run(u1, TestFactory.futureInput("sp1", "school-a")).ok);
        Result<ReservationEntity> second = uc.run(u2, TestFactory.futureInput("sp1", "school-a"));
        assertFalse(second.ok);
    }
}
