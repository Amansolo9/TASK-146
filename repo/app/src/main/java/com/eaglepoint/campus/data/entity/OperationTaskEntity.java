package com.eaglepoint.campus.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "operation_tasks", indices = {
        @Index(value = {"category", "priority", "sequenceNo"}),
        @Index("state"), @Index("linkedReservationId"),
        @Index("schoolId"), @Index("departmentId"), @Index("classId")})
public class OperationTaskEntity {
    @PrimaryKey @NonNull public String id = "";
    @NonNull public String category = "general";
    public int priority;
    public int sequenceNo;
    public String linkedReservationId;
    @NonNull public String state = "queued"; // queued|hold|fire|rush|cancel|done
    public long createdAt;
    public long updatedAt;
    public String title;

    /** Organization ownership used for RBAC boundary enforcement. */
    @NonNull public String schoolId = "";
    public String departmentId;
    public String classId;
}
