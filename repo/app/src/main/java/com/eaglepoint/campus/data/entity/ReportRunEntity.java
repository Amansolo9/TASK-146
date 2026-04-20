package com.eaglepoint.campus.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "report_runs")
public class ReportRunEntity {
    @PrimaryKey @NonNull public String id = "";
    @NonNull public String reportType = "";
    public String filtersBlob;
    public String createdBy;
    public long createdAt;
    @NonNull public String status = "complete";
}
