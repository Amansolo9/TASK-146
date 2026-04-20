package com.eaglepoint.campus.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "export_jobs")
public class ExportJobEntity {
    @PrimaryKey @NonNull public String id = "";
    @NonNull public String exportType = "";
    public boolean maskedFlag;
    public boolean encryptedFlag;
    public String reauthUserId;
    public long createdAt;
    @NonNull public String status = "queued";
    public String outputPath;
}
