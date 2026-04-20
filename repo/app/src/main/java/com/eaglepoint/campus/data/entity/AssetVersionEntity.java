package com.eaglepoint.campus.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "asset_versions", indices = {@Index(value = {"assetId","versionNo"}, unique = true)})
public class AssetVersionEntity {
    @PrimaryKey @NonNull public String id = "";
    @NonNull public String assetId = "";
    public int versionNo;
    public String snapshotBlob; // JSON
    public String diffSummary;
    public String actorUserId;
    public long createdAt;
}
