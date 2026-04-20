package com.eaglepoint.campus.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "audit_log", indices = {
        @Index(value = {"entityType", "entityId"}),
        @Index("createdAt")})
public class AuditLogEntity {
    @PrimaryKey @NonNull public String id = "";
    @NonNull public String entityType = "";
    @NonNull public String entityId = "";
    public String actorUserId;
    @NonNull public String actionType = "";
    public String beforeSummary;
    public String afterSummary;
    public long createdAt;
    public boolean compacted;
}
