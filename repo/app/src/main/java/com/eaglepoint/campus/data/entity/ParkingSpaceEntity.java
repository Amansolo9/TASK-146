package com.eaglepoint.campus.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "parking_spaces", indices = {
        @Index(value = {"lotId", "spaceCode"}, unique = true),
        @Index("status")})
public class ParkingSpaceEntity {
    @PrimaryKey @NonNull public String id = "";
    @NonNull public String lotId = "";
    @NonNull public String spaceCode = "";
    @NonNull public String status = "available"; // available|occupied|reserved|unavailable
    public int optimisticLockVersion;
}
