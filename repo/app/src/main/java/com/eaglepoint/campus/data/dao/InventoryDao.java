package com.eaglepoint.campus.data.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.eaglepoint.campus.data.entity.InventoryResourceEntity;
import com.eaglepoint.campus.data.entity.ServiceCounterEntity;

import java.util.List;

@Dao
public interface InventoryDao {
    // ── inventory_resources ─────────────────────────────
    @Insert(onConflict = OnConflictStrategy.ABORT) void insertInventory(InventoryResourceEntity r);
    @Update void updateInventory(InventoryResourceEntity r);

    @Query("SELECT * FROM inventory_resources WHERE id = :id")
    InventoryResourceEntity findInventory(String id);

    @Query("SELECT * FROM inventory_resources WHERE schoolId = :school AND availableStock > 0 ORDER BY assetId")
    List<InventoryResourceEntity> availableBySchool(String school);

    @Query("SELECT * FROM inventory_resources WHERE schoolId = :school ORDER BY assetId")
    List<InventoryResourceEntity> listBySchool(String school);

    /** Atomic decrement guarded by stock > 0 and version. */
    @Query("UPDATE inventory_resources SET availableStock = availableStock - 1, " +
           "optimisticLockVersion = optimisticLockVersion + 1, updatedAt = :now " +
           "WHERE id = :id AND availableStock > 0 AND optimisticLockVersion = :expectedVersion")
    int casDecrement(String id, int expectedVersion, long now);

    /** Atomic increment on release. */
    @Query("UPDATE inventory_resources SET availableStock = availableStock + 1, " +
           "optimisticLockVersion = optimisticLockVersion + 1, updatedAt = :now " +
           "WHERE id = :id AND availableStock < totalStock")
    int increment(String id, long now);

    // ── service_counters ────────────────────────────────
    @Insert(onConflict = OnConflictStrategy.ABORT) void insertCounter(ServiceCounterEntity c);
    @Update void updateCounter(ServiceCounterEntity c);

    @Query("SELECT * FROM service_counters WHERE id = :id")
    ServiceCounterEntity findCounter(String id);

    @Query("SELECT * FROM service_counters WHERE schoolId = :school AND status = 'open' ORDER BY code")
    List<ServiceCounterEntity> openBySchool(String school);

    @Query("UPDATE service_counters SET currentOccupancy = currentOccupancy + 1, " +
           "optimisticLockVersion = optimisticLockVersion + 1, updatedAt = :now " +
           "WHERE id = :id AND currentOccupancy < capacity AND status = 'open' " +
           "AND optimisticLockVersion = :expectedVersion")
    int casIncrementOccupancy(String id, int expectedVersion, long now);

    @Query("UPDATE service_counters SET currentOccupancy = currentOccupancy - 1, " +
           "optimisticLockVersion = optimisticLockVersion + 1, updatedAt = :now " +
           "WHERE id = :id AND currentOccupancy > 0")
    int decrementOccupancy(String id, long now);
}
