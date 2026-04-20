package com.eaglepoint.campus.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "local_account_balances")
public class AccountBalanceEntity {
    @PrimaryKey @NonNull public String userId = "";
    public int pointsBalance = 100;
    public long updatedAt;
}
