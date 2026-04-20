package com.eaglepoint.campus.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "master_data_import_batches")
public class ImportBatchEntity {
    @PrimaryKey @NonNull public String id = "";
    @NonNull public String entityType = "";
    @NonNull public String filename = "";
    public long createdAt;
    @NonNull public String createdBy = "";
    @NonNull public String status = "pending"; // pending|validated|committed|failed
}
