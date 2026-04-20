package com.eaglepoint.campus.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "printer_devices")
public class PrinterDeviceEntity {
    @PrimaryKey @NonNull public String id = "";
    @NonNull public String deviceName = "";
    @NonNull public String connectionType = "bluetooth"; // bluetooth|usb
    public boolean pairedStatus;
    public boolean activeFlag;
}
