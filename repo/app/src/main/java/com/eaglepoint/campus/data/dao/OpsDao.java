package com.eaglepoint.campus.data.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.eaglepoint.campus.data.entity.OperationTaskEntity;
import com.eaglepoint.campus.data.entity.OperationTaskHistoryEntity;

import java.util.List;

@Dao
public interface OpsDao {
    @Insert(onConflict = OnConflictStrategy.ABORT) void insert(OperationTaskEntity t);
    @Update void update(OperationTaskEntity t);
    @Insert void insertHistory(OperationTaskHistoryEntity h);

    @Query("SELECT * FROM operation_tasks WHERE id = :id") OperationTaskEntity findById(String id);

    /** Admin/global read. Callers must have verified administrator scope. */
    @Query("SELECT * FROM operation_tasks WHERE state IN ('queued','hold','fire','rush') " +
            "ORDER BY priority DESC, sequenceNo ASC")
    List<OperationTaskEntity> boardAll();

    /** Non-admin read: restrict to the actor's school. */
    @Query("SELECT * FROM operation_tasks WHERE state IN ('queued','hold','fire','rush') " +
            "AND schoolId = :schoolId ORDER BY priority DESC, sequenceNo ASC")
    List<OperationTaskEntity> boardForSchool(String schoolId);

    /** Non-admin read narrowed further to a department within the actor's school. */
    @Query("SELECT * FROM operation_tasks WHERE state IN ('queued','hold','fire','rush') " +
            "AND schoolId = :schoolId AND departmentId = :departmentId " +
            "ORDER BY priority DESC, sequenceNo ASC")
    List<OperationTaskEntity> boardForDepartment(String schoolId, String departmentId);

    @Query("UPDATE operation_tasks SET state = :newState, updatedAt = :now WHERE id = :id AND state = :expected")
    int casState(String id, String expected, String newState, long now);
}
