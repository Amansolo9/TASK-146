package com.eaglepoint.campus.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "reservation_history", indices = {@Index("reservationId")})
public class ReservationHistoryEntity {
    @PrimaryKey @NonNull public String id = "";
    @NonNull public String reservationId = "";
    public String oldState;
    public String newState;
    public String actorUserId;
    public String reason;
    public long createdAt;
}
