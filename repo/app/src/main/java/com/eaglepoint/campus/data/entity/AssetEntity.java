package com.eaglepoint.campus.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "assets", indices = {
        @Index(value = {"assetTag", "schoolId"}, unique = true),
        @Index("category"), @Index("title")})
public class AssetEntity {
    @PrimaryKey @NonNull public String id = "";
    @NonNull public String assetTag = "";
    @NonNull public String schoolId = "";
    @NonNull public String title = "";
    @NonNull public String category = "textbook";
    @NonNull public String lifecycleStatus = "draft"; // draft|listed|delisted|disabled
    public int versionNo;
    public String currentSnapshotHash;
    public long createdAt;
    public long updatedAt;
}
