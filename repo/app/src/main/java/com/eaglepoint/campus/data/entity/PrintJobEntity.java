package com.eaglepoint.campus.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "print_jobs", indices = {
        @Index("status"), @Index("nextRetryAt"),
        @Index(value = "idempotencyKey", unique = true)})
public class PrintJobEntity {
    @PrimaryKey @NonNull public String id = "";
    public String taskId;
    public String reservationId;
    @NonNull public String printerType = "bluetooth"; // bluetooth|usb
    public String payloadRef;   // path or inline content id
    public int attemptCount;
    @NonNull public String status = "queued"; // queued|printing|printed|failed|canceled|abandoned
    public long nextRetryAt;
    public long createdAt;
    public long updatedAt;
    @NonNull public String idempotencyKey = "";
    public String printerId;
}
