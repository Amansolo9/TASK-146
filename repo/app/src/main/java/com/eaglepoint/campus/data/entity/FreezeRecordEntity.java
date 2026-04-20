package com.eaglepoint.campus.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "freeze_records", indices = {@Index(value = {"userId", "endAt"})})
public class FreezeRecordEntity {
    @PrimaryKey @NonNull public String id = "";
    @NonNull public String userId = "";
    public long startAt;
    public long endAt;
    public String triggerRule;
    public String overriddenBy;
    public String overrideReason;
}
