package com.eaglepoint.campus.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "parking_lots")
public class ParkingLotEntity {
    @PrimaryKey @NonNull public String id = "";
    @NonNull public String schoolId = "";
    @NonNull public String name = "";
    /** Minutes since midnight. */
    public int openTimeMin = 6 * 60;
    public int closeTimeMin = 22 * 60;
    public int capacity;
    public String pricingRuleId;
}
