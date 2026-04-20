package com.eaglepoint.campus.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "space_status_history", indices = {@Index("spaceId")})
public class SpaceStatusHistoryEntity {
    @PrimaryKey @NonNull public String id = "";
    @NonNull public String spaceId = "";
    public String oldStatus;
    public String newStatus;
    public String operatorUserId;
    public long createdAt;
}
