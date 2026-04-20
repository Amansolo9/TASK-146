package com.eaglepoint.campus.data.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.eaglepoint.campus.data.entity.PrintJobEntity;
import com.eaglepoint.campus.data.entity.PrinterDeviceEntity;

import java.util.List;

@Dao
public interface PrintDao {
    @Insert(onConflict = OnConflictStrategy.ABORT) long insert(PrintJobEntity j);
    @Update void update(PrintJobEntity j);

    @Query("SELECT * FROM print_jobs WHERE id = :id") PrintJobEntity findById(String id);
    @Query("SELECT * FROM print_jobs WHERE idempotencyKey = :k LIMIT 1") PrintJobEntity findByIdemKey(String k);

    @Query("SELECT * FROM print_jobs WHERE status IN ('queued','failed') AND nextRetryAt <= :now ORDER BY createdAt LIMIT 20")
    List<PrintJobEntity> dueJobs(long now);

    @Query("UPDATE print_jobs SET status = :status, attemptCount = :attempts, nextRetryAt = :next, updatedAt = :now " +
           "WHERE id = :id")
    void updateRetry(String id, String status, int attempts, long next, long now);

    @Insert(onConflict = OnConflictStrategy.REPLACE) void upsertPrinter(PrinterDeviceEntity p);
    @Query("SELECT * FROM printer_devices") List<PrinterDeviceEntity> printers();
    @Query("SELECT * FROM printer_devices WHERE id = :id") PrinterDeviceEntity findPrinter(String id);
}
