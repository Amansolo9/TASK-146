package com.eaglepoint.campus.data.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.eaglepoint.campus.data.entity.ReservationDedupKeyEntity;
import com.eaglepoint.campus.data.entity.ReservationEntity;
import com.eaglepoint.campus.data.entity.ReservationHistoryEntity;
import com.eaglepoint.campus.data.entity.ReservationLockEntity;

import java.util.List;

@Dao
public interface ReservationDao {
    @Insert(onConflict = OnConflictStrategy.ABORT) void insert(ReservationEntity r);
    @Update void update(ReservationEntity r);

    @Query("SELECT * FROM reservations WHERE id = :id")
    ReservationEntity findById(String id);

    @Query("SELECT * FROM reservations WHERE confirmationToken = :t LIMIT 1")
    ReservationEntity findByToken(String t);

    @Query("UPDATE reservations SET state = :newState, optimisticLockVersion = optimisticLockVersion + 1, updatedAt = :now " +
           "WHERE id = :id AND optimisticLockVersion = :expectedVersion AND state = :expectedState")
    int casState(String id, String expectedState, int expectedVersion, String newState, long now);

    @Query("UPDATE reservations SET startTime = :start, endTime = :end, optimisticLockVersion = optimisticLockVersion + 1, updatedAt = :now " +
           "WHERE id = :id")
    void updateTimes(String id, long start, long end, long now);

    @Query("UPDATE reservations SET breachFlag = :flag, updatedAt = :now WHERE id = :id")
    void setBreachFlag(String id, boolean flag, long now);

    /**
     * Filter-aware page that supports the explicit breach-flag filter used by reporting/history
     * UIs and by filter chips labeled "breach" (Option B: state remains the primary lifecycle,
     * breachFlag is a first-class filterable attribute).
     */
    @Query("SELECT * FROM reservations WHERE " +
           "(:school IS NULL OR schoolId = :school) AND " +
           "(:breachOnly = 0 OR breachFlag = 1) " +
           "ORDER BY startTime DESC LIMIT :limit OFFSET :offset")
    List<ReservationEntity> pageBreach(String school, int breachOnly, int limit, int offset);

    @Query("SELECT COUNT(*) FROM reservations WHERE (:school IS NULL OR schoolId = :school) AND breachFlag = 1")
    int countBreach(String school);

    @Query("SELECT * FROM reservations WHERE state IN ('confirmed','rescheduled') AND startTime <= :cutoff")
    List<ReservationEntity> findConfirmedPastStart(long cutoff);

    /** Terminal reservations eligible for settlement (not yet settled). */
    @Query("SELECT * FROM reservations WHERE state IN ('checked_out','timed_out') AND settledFlag = 0")
    List<ReservationEntity> findSettlementEligible();

    @Query("UPDATE reservations SET settledFlag = 1, settledAt = :now WHERE id = :id AND settledFlag = 0")
    int markSettled(String id, long now);

    /**
     * Admin-global paging (schoolId null) or per-school. Status null means all.
     * Use for reservation list UI; ScopePolicy decides the filter.
     */
    @Query("SELECT * FROM reservations WHERE " +
           "(:school IS NULL OR schoolId = :school) AND " +
           "(:state IS NULL OR state = :state) AND " +
           "(:requesterId IS NULL OR requesterUserId = :requesterId) AND " +
           "startTime BETWEEN :from AND :to " +
           "ORDER BY startTime DESC LIMIT :limit OFFSET :offset")
    List<ReservationEntity> pageByFilter(String school, String state, String requesterId,
                                         long from, long to, int limit, int offset);

    @Query("SELECT COUNT(*) FROM reservations WHERE (:school IS NULL OR schoolId = :school) " +
           "AND state = 'confirmed' AND startTime BETWEEN :from AND :to")
    int countConfirmed(String school, long from, long to);

    @Query("SELECT COUNT(*) FROM reservations WHERE (:school IS NULL OR schoolId = :school) " +
           "AND state = 'draft' AND createdAt BETWEEN :from AND :to")
    int countDraft(String school, long from, long to);

    // history
    @Insert void insertHistory(ReservationHistoryEntity h);
    @Query("SELECT * FROM reservation_history WHERE reservationId = :id ORDER BY createdAt")
    List<ReservationHistoryEntity> history(String id);

    // locks
    @Insert(onConflict = OnConflictStrategy.ABORT) void insertLock(ReservationLockEntity l);
    @Query("UPDATE reservation_locks SET lockStatus = 'released', releasedAt = :now WHERE reservationId = :rid")
    void releaseLocks(String rid, long now);

    @Query("SELECT COUNT(*) FROM reservation_locks WHERE resourceType = :rt AND resourceId = :rid AND lockStatus = 'held'")
    int heldLockCount(String rt, String rid);

    /**
     * Transaction-safe dedup: insert-or-abort. Callers MUST invoke within the reservation
     * transaction; a constraint failure indicates a live duplicate submission.
     */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    void insertDedupKey(ReservationDedupKeyEntity k);

    @Query("DELETE FROM reservation_dedup_keys WHERE expiresAt < :now")
    int pruneDedupKeys(long now);
}
