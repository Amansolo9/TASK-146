package com.eaglepoint.campus.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "operation_task_history", indices = {@Index("taskId")})
public class OperationTaskHistoryEntity {
    @PrimaryKey @NonNull public String id = "";
    @NonNull public String taskId = "";
    public String oldState;
    public String newState;
    public String actorUserId;
    public long createdAt;
}
