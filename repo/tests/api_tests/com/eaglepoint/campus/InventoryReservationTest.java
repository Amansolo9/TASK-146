package com.eaglepoint.campus;

import android.content.Context;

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
import com.eaglepoint.campus.domain.usecase.AssetQueryUseCase;
import com.eaglepoint.campus.domain.usecase.CancelReservationUseCase;
import com.eaglepoint.campus.domain.usecase.CreateReservationUseCase;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.List;
import java.util.UUID;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class InventoryReservationTest {
    AppDatabase db;
    ScopePolicy scope;
    UserEntity student;

    @Before public void setUp() {
        Context ctx = ApplicationProvider.getApplicationContext();
        db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase.class).allowMainThreadQueries().build();
        AppDatabase.setForTest(db);
        scope = new ScopePolicy(db.users());
        student = TestFactory.student(db, "school-a");
    }
    @After public void tearDown() { db.close(); }

    private InventoryResourceEntity seedInventory(String school, int stock) {
        AssetEntity a = new AssetEntity();
        a.id = UUID.randomUUID().toString();
        a.assetTag = "TAG-" + a.id.substring(0,4);
        a.schoolId = school; a.title = "Algebra Textbook"; a.category = "textbook";
        a.createdAt = System.currentTimeMillis(); a.updatedAt = a.createdAt;
        db.assets().insert(a);
        InventoryResourceEntity inv = new InventoryResourceEntity();
        inv.id = UUID.randomUUID().toString();
        inv.assetId = a.id; inv.schoolId = school;
        inv.totalStock = stock; inv.availableStock = stock; inv.optimisticLockVersion = 1;
        inv.createdAt = System.currentTimeMillis(); inv.updatedAt = inv.createdAt;
        db.inventory().insertInventory(inv);
        return inv;
    }

    private ServiceCounterEntity seedCounter(String school, int capacity) {
        ServiceCounterEntity sc = new ServiceCounterEntity();
        sc.id = UUID.randomUUID().toString();
        sc.code = "C-" + sc.id.substring(0,4);
        sc.schoolId = school; sc.name = "Help Desk";
        sc.capacity = capacity; sc.currentOccupancy = 0; sc.optimisticLockVersion = 1;
        sc.status = "open";
        sc.createdAt = System.currentTimeMillis(); sc.updatedAt = sc.createdAt;
        db.inventory().insertCounter(sc);
        return sc;
    }

    private CreateReservationUseCase.Input in(String resType, String resId, String school) {
        CreateReservationUseCase.Input in = new CreateReservationUseCase.Input();
        in.reservationType = "asset".equals(resType) || "textbook".equals(resType) ? "asset"
                : "service_counter".equals(resType) ? "service_counter" : "parking";
        in.resourceType = resType;
        in.resourceId = resId;
        in.schoolId = school;
        in.startTime = System.currentTimeMillis() + 3600_000;
        in.endTime = in.startTime + 3600_000;
        return in;
    }

    @Test public void assetReservation_decrementsInventory() {
        InventoryResourceEntity inv = seedInventory("school-a", 2);
        Result<ReservationEntity> r = new CreateReservationUseCase(db, scope).run(student, in("asset", inv.id, "school-a"));
        assertTrue(String.valueOf(r.error), r.ok);
        assertEquals(1, db.inventory().findInventory(inv.id).availableStock);
    }

    @Test public void assetReservation_exhaustedStock_rejected() {
        InventoryResourceEntity inv = seedInventory("school-a", 1);
        CreateReservationUseCase uc = new CreateReservationUseCase(db, scope);
        assertTrue(uc.run(student, in("asset", inv.id, "school-a")).ok);
        UserEntity other = TestFactory.student(db, "school-a");
        // Different actor to avoid dedup collision
        CreateReservationUseCase.Input next = in("asset", inv.id, "school-a");
        next.startTime += 1000; next.endTime += 1000;
        Result<ReservationEntity> r2 = uc.run(other, next);
        assertFalse(r2.ok);
        assertEquals(ErrorCodes.CAPACITY_FULL, r2.error.code);
    }

    @Test public void serviceCounter_enforcesCapacity() {
        ServiceCounterEntity sc = seedCounter("school-a", 1);
        CreateReservationUseCase uc = new CreateReservationUseCase(db, scope);
        assertTrue(uc.run(student, in("service_counter", sc.id, "school-a")).ok);
        assertEquals(1, db.inventory().findCounter(sc.id).currentOccupancy);
        UserEntity other = TestFactory.student(db, "school-a");
        CreateReservationUseCase.Input next = in("service_counter", sc.id, "school-a");
        next.startTime += 1000; next.endTime += 1000;
        Result<ReservationEntity> r2 = uc.run(other, next);
        assertFalse(r2.ok);
        assertEquals(ErrorCodes.CAPACITY_FULL, r2.error.code);
    }

    @Test public void incompatibleCombo_rejected() {
        InventoryResourceEntity inv = seedInventory("school-a", 1);
        CreateReservationUseCase.Input badIn = in("asset", inv.id, "school-a");
        badIn.reservationType = "parking"; // mismatch
        Result<ReservationEntity> r = new CreateReservationUseCase(db, scope).run(student, badIn);
        assertFalse(r.ok);
        assertEquals(ErrorCodes.VALIDATION, r.error.code);
    }

    @Test public void scopeCheck_crossSchoolAssetDenied() {
        InventoryResourceEntity inv = seedInventory("school-b", 2);
        CreateReservationUseCase.Input badIn = in("asset", inv.id, "school-b");
        // Student in school-a requesting school-b should be rejected by ScopePolicy.assertReservationCreate
        Result<ReservationEntity> r = new CreateReservationUseCase(db, scope).run(student, badIn);
        assertFalse(r.ok);
    }

    @Test public void cancelInventoryReservation_restoresStock() {
        InventoryResourceEntity inv = seedInventory("school-a", 1);
        Result<ReservationEntity> r = new CreateReservationUseCase(db, scope).run(student, in("asset", inv.id, "school-a"));
        assertTrue(r.ok);
        assertEquals(0, db.inventory().findInventory(inv.id).availableStock);
        Result<ReservationEntity> c = new CancelReservationUseCase(db, scope).run(student, r.data.id, "changed mind");
        assertTrue(String.valueOf(c.error), c.ok);
        assertEquals(1, db.inventory().findInventory(inv.id).availableStock);
    }

    @Test public void cancelCounterReservation_decrementsOccupancy() {
        ServiceCounterEntity sc = seedCounter("school-a", 2);
        Result<ReservationEntity> r = new CreateReservationUseCase(db, scope).run(student, in("service_counter", sc.id, "school-a"));
        assertTrue(r.ok);
        assertEquals(1, db.inventory().findCounter(sc.id).currentOccupancy);
        Result<ReservationEntity> c = new CancelReservationUseCase(db, scope).run(student, r.data.id, "bye");
        assertTrue(c.ok);
        assertEquals(0, db.inventory().findCounter(sc.id).currentOccupancy);
    }

    @Test public void adminSeesAssetsFromSchoolWithNoUsers() {
        // school-b has assets but no users
        AssetEntity a = new AssetEntity();
        a.id = UUID.randomUUID().toString();
        a.assetTag = "SB1"; a.schoolId = "school-b"; a.title = "Lonely Book"; a.category = "textbook";
        a.createdAt = System.currentTimeMillis(); a.updatedAt = a.createdAt;
        db.assets().insert(a);

        UserEntity admin = TestFactory.admin(db);
        AssetQueryUseCase uc = new AssetQueryUseCase(db, scope);
        List<AssetEntity> all = uc.list(admin, 100, 0);
        boolean found = false;
        for (AssetEntity x : all) if ("school-b".equals(x.schoolId)) { found = true; break; }
        assertTrue("admin must see assets in schools with zero users", found);

        // Non-admin in school-a must not see school-b
        List<AssetEntity> mine = uc.list(student, 100, 0);
        for (AssetEntity x : mine) assertNotEquals("school-b", x.schoolId);
    }
}
