package com.eaglepoint.campus.data.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.eaglepoint.campus.data.entity.AccountBalanceEntity;
import com.eaglepoint.campus.data.entity.AuditLogEntity;
import com.eaglepoint.campus.data.entity.BreachEventEntity;
import com.eaglepoint.campus.data.entity.FreezeRecordEntity;
import com.eaglepoint.campus.data.entity.ExportJobEntity;
import com.eaglepoint.campus.data.entity.ReportRunEntity;

import java.util.List;

@Dao
public interface GovernanceDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) void upsertBalance(AccountBalanceEntity b);
    @Query("SELECT * FROM local_account_balances WHERE userId = :uid") AccountBalanceEntity balance(String uid);
    @Query("UPDATE local_account_balances SET pointsBalance = pointsBalance - :pts, updatedAt = :now WHERE userId = :uid")
    int deduct(String uid, int pts, long now);

    @Insert void insertBreach(BreachEventEntity e);
    @Query("SELECT COUNT(*) FROM breach_events WHERE userId = :uid AND createdAt >= :since")
    int breachCount(String uid, long since);

    @Insert void insertFreeze(FreezeRecordEntity f);
    @Update void updateFreeze(FreezeRecordEntity f);
    @Query("SELECT * FROM freeze_records WHERE userId = :uid AND overriddenBy IS NULL AND endAt > :now ORDER BY endAt DESC LIMIT 1")
    FreezeRecordEntity activeFreeze(String uid, long now);

    @Insert void insertAudit(AuditLogEntity a);
    @Query("SELECT * FROM audit_log WHERE createdAt < :before AND compacted = 0 LIMIT :limit")
    List<AuditLogEntity> compactible(long before, int limit);
    @Query("UPDATE audit_log SET compacted = 1 WHERE id IN (:ids)")
    void markCompacted(List<String> ids);

    @Insert void insertReportRun(ReportRunEntity r);
    @Insert void insertExportJob(ExportJobEntity e);
    @Update void updateExportJob(ExportJobEntity e);
}
