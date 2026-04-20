package com.eaglepoint.campus.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "chargeback_rules")
public class ChargebackRuleEntity {
    @PrimaryKey @NonNull public String id = "";
    @NonNull public String name = "";
    public int freeMinutes = 30;
    public double hourlyRateUsd = 2.00;
    public boolean activeFlag = true;
}
