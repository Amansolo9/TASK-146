package com.eaglepoint.campus.data.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.data.entity.UserClassAssignmentEntity;

import java.util.List;

@Dao
public interface UserDao {
    @Insert(onConflict = OnConflictStrategy.ABORT) void insert(UserEntity u);
    @Update void update(UserEntity u);

    @Query("SELECT * FROM users WHERE username = :username LIMIT 1")
    UserEntity findByUsername(String username);

    @Query("SELECT * FROM users WHERE id = :id")
    UserEntity findById(String id);

    @Query("SELECT * FROM users")
    List<UserEntity> all();

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    void assignClass(UserClassAssignmentEntity a);

    @Query("SELECT classId FROM user_class_assignments WHERE userId = :userId")
    List<String> classIdsForUser(String userId);

    @Query("UPDATE users SET failedLoginCount = :c WHERE id = :id")
    void setFailedLoginCount(String id, int c);

    @Query("UPDATE users SET lastLoginAt = :t WHERE id = :id")
    void setLastLogin(String id, long t);

    @Query("UPDATE users SET lastSensitiveReauthAt = :t WHERE id = :id")
    void setLastSensitiveReauth(String id, long t);
}
