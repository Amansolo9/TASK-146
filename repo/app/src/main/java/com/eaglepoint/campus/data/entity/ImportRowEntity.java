package com.eaglepoint.campus.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "master_data_import_rows", indices = {@Index("batchId")})
public class ImportRowEntity {
    @PrimaryKey @NonNull public String id = "";
    @NonNull public String batchId = "";
    public int rowIndex;
    public String rawPayload;
    public String validationErrors;
    public boolean acceptedFlag;
}
