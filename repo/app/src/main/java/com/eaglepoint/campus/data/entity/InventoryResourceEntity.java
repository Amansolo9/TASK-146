package com.eaglepoint.campus.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Inventory-controlled reservable resource. Bound to an asset (textbook, product, property,
 * content asset) and a school. Stock is decremented inside the reservation transaction and
 * restored on cancel/expiry.
 */
@Entity(tableName = "inventory_resources",
        indices = {@Index(value = {"assetId", "schoolId"}, unique = true), @Index("schoolId")})
public class InventoryResourceEntity {
    @PrimaryKey @NonNull public String id = "";
    @NonNull public String assetId = "";
    @NonNull public String schoolId = "";
    public int totalStock;
    public int availableStock;
    public int optimisticLockVersion;
    public long createdAt;
    public long updatedAt;
}
