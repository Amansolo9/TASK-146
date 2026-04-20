package com.eaglepoint.campus.data.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.eaglepoint.campus.data.entity.ChargebackRuleEntity;
import com.eaglepoint.campus.data.entity.ParkingLotEntity;
import com.eaglepoint.campus.data.entity.ParkingSpaceEntity;
import com.eaglepoint.campus.data.entity.SpaceStatusHistoryEntity;

import java.util.List;

@Dao
public interface ParkingDao {
    @Insert(onConflict = OnConflictStrategy.ABORT) void insertLot(ParkingLotEntity l);
    @Insert(onConflict = OnConflictStrategy.ABORT) void insertSpace(ParkingSpaceEntity s);
    @Insert(onConflict = OnConflictStrategy.ABORT) void insertChargeback(ChargebackRuleEntity c);
    @Insert void insertSpaceHistory(SpaceStatusHistoryEntity h);

    @Query("SELECT * FROM parking_lots WHERE id = :id") ParkingLotEntity findLot(String id);
    @Query("SELECT * FROM parking_lots WHERE schoolId = :school") List<ParkingLotEntity> lotsBySchool(String school);
    @Query("SELECT * FROM parking_lots") List<ParkingLotEntity> lotsAll();
    @Query("SELECT * FROM parking_spaces WHERE id = :id") ParkingSpaceEntity findSpace(String id);
    @Query("SELECT * FROM parking_spaces WHERE lotId = :lot") List<ParkingSpaceEntity> spacesByLot(String lot);

    @Query("SELECT * FROM chargeback_rules WHERE id = :id") ChargebackRuleEntity findRule(String id);
    @Query("SELECT * FROM chargeback_rules WHERE activeFlag = 1 LIMIT 1") ChargebackRuleEntity defaultActiveRule();

    /** Optimistic update. */
    @Query("UPDATE parking_spaces SET status = :newStatus, optimisticLockVersion = optimisticLockVersion + 1 " +
           "WHERE id = :id AND status = :expectedStatus AND optimisticLockVersion = :expectedVersion")
    int casSpaceStatus(String id, String expectedStatus, int expectedVersion, String newStatus);

    @Query("SELECT COUNT(*) FROM parking_spaces WHERE lotId = :lot AND status IN ('occupied','reserved')")
    int countInUseInLot(String lot);
}
