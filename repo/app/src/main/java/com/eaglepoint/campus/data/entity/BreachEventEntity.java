package com.eaglepoint.campus.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "breach_events", indices = {@Index(value = {"userId", "createdAt"})})
public class BreachEventEntity {
    @PrimaryKey @NonNull public String id = "";
    @NonNull public String userId = "";
    public String reservationId;
    @NonNull public String breachType = "late_cancel";
    public long createdAt;
}
