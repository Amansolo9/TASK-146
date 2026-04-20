package com.eaglepoint.campus.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "reservations",
        indices = {
            @Index(value = "confirmationToken", unique = true),
            @Index(value = {"schoolId", "state", "startTime"}),
            @Index(value = {"requesterUserId", "startTime"})
        })
public class ReservationEntity {
    @PrimaryKey @NonNull public String id = "";
    @NonNull public String requesterUserId = "";
    @NonNull public String schoolId = "";
    public String departmentId;
    public String classId;
    @NonNull public String reservationType = "parking"; // parking|asset|service_counter
    @NonNull public String state = "draft";
    public long startTime;
    public long endTime;
    @NonNull public String confirmationToken = "";
    public int optimisticLockVersion;
    public boolean breachFlag;
    /** Set when WorkloadSettlementUseCase has finalized chargeback accounting for this row. */
    public boolean settledFlag;
    public long settledAt;
    public long createdAt;
    public long updatedAt;

    /** Target resource: space id, asset id, counter id. */
    public String resourceType;
    public String resourceId;
}
