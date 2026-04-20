package com.eaglepoint.campus.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Service-counter reservable resource. Capacity models concurrent slot occupancy; unlike parking
 * spaces (one-to-one), service counters allow multiple reservations up to capacity at once.
 */
@Entity(tableName = "service_counters",
        indices = {@Index(value = {"code", "schoolId"}, unique = true), @Index("schoolId")})
public class ServiceCounterEntity {
    @PrimaryKey @NonNull public String id = "";
    @NonNull public String code = "";
    @NonNull public String schoolId = "";
    @NonNull public String name = "";
    public int capacity;
    public int currentOccupancy;
    public int optimisticLockVersion;
    @NonNull public String status = "open"; // open|closed
    public long createdAt;
    public long updatedAt;
}
