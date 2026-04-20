package com.eaglepoint.campus.data.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.eaglepoint.campus.data.entity.AssetEntity;
import com.eaglepoint.campus.data.entity.AssetVersionEntity;
import com.eaglepoint.campus.data.entity.ImportBatchEntity;
import com.eaglepoint.campus.data.entity.ImportRowEntity;

import java.util.List;

@Dao
public interface AssetDao {
    @Insert(onConflict = OnConflictStrategy.ABORT) void insert(AssetEntity a);
    @Update void update(AssetEntity a);
    @Insert void insertVersion(AssetVersionEntity v);

    @Query("SELECT * FROM assets WHERE id = :id") AssetEntity findById(String id);
    @Query("SELECT * FROM assets WHERE assetTag = :tag AND schoolId = :school LIMIT 1")
    AssetEntity findByTagAndSchool(String tag, String school);
    @Query("SELECT * FROM assets WHERE schoolId = :school ORDER BY title LIMIT :limit OFFSET :offset")
    List<AssetEntity> page(String school, int limit, int offset);

    /** Admin-wide page: does not depend on user enumeration. Schools with assets but zero users
     *  still appear. Non-admin callers must not use this. */
    @Query("SELECT * FROM assets ORDER BY schoolId, title LIMIT :limit OFFSET :offset")
    List<AssetEntity> pageAll(int limit, int offset);

    @Query("SELECT DISTINCT schoolId FROM assets ORDER BY schoolId")
    List<String> distinctSchoolIds();
    @Query("SELECT * FROM assets WHERE schoolId = :school AND (title LIKE '%' || :q || '%' OR assetTag LIKE '%' || :q || '%')")
    List<AssetEntity> search(String school, String q);

    @Query("SELECT * FROM asset_versions WHERE assetId = :id ORDER BY versionNo")
    List<AssetVersionEntity> versions(String id);

    @Insert void insertBatch(ImportBatchEntity b);
    @Update void updateBatch(ImportBatchEntity b);
    @Insert void insertRows(List<ImportRowEntity> rows);
    @Query("SELECT * FROM master_data_import_rows WHERE batchId = :b") List<ImportRowEntity> rows(String b);
    @Query("SELECT * FROM master_data_import_batches WHERE id = :id") ImportBatchEntity findBatch(String id);
}
