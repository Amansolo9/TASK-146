package com.eaglepoint.campus.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;

@Entity(tableName = "user_class_assignments",
        primaryKeys = {"userId", "classId"},
        indices = {@Index("classId")})
public class UserClassAssignmentEntity {
    @NonNull public String userId = "";
    @NonNull public String classId = "";
}
