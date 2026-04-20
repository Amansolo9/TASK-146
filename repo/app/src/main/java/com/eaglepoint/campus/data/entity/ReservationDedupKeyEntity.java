package com.eaglepoint.campus.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Transaction-safe duplicate-submission guard.
 *
 * A row is inserted in the same transaction as the reservation; the primary key acts as a
 * DB-level uniqueness lock for the (user|type|resourceType|resourceId|secondBucket) tuple.
 * Because SQLite UNIQUE enforcement is atomic within a transaction, concurrent submissions
 * racing to insert the same key will fail deterministically with a constraint error.
 */
@Entity(tableName = "reservation_dedup_keys", indices = {@Index("expiresAt")})
public class ReservationDedupKeyEntity {
    @PrimaryKey @NonNull public String key = "";
    @NonNull public String reservationId = "";
    public long createdAt;
    public long expiresAt;
}
