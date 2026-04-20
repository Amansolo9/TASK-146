package com.eaglepoint.campus.data.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "users", indices = {@Index(value = "username", unique = true)})
public class UserEntity {
    @PrimaryKey @NonNull public String id = "";
    @NonNull public String username = "";
    @NonNull public String passwordHash = "";
    @NonNull public String role = "STUDENT";
    @NonNull public String status = "ACTIVE";
    public String schoolId;
    public String departmentId;
    public long createdAt;
    public long lastLoginAt;
    public int failedLoginCount;
    public long lastSensitiveReauthAt;
}
