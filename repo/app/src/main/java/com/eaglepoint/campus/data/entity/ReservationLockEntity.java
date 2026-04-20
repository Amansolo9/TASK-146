package com.eaglepoint.campus.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "reservation_locks", indices = {
        @Index(value = {"resourceType", "resourceId", "lockStatus"}),
        @Index("reservationId")})
public class ReservationLockEntity {
    @PrimaryKey @NonNull public String id = "";
    @NonNull public String reservationId = "";
    @NonNull public String resourceType = "";
    @NonNull public String resourceId = "";
    public long lockedAt;
    public long releasedAt;
    @NonNull public String lockStatus = "held"; // held|released
}
