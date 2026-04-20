package com.eaglepoint.campus;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.AssetEntity;
import com.eaglepoint.campus.data.entity.AssetVersionEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.ErrorCodes;
import com.eaglepoint.campus.domain.Result;
import com.eaglepoint.campus.domain.usecase.AssetGovernanceUseCase;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.List;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class AssetGovernanceTest {
    AppDatabase db;
    AssetGovernanceUseCase uc;

    @Before public void setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase.class)
                .allowMainThreadQueries().build();
        uc = new AssetGovernanceUseCase(db);
    }
    @After public void tearDown() { db.close(); }

    private AssetEntity input(String tag, String school, String title) {
        AssetEntity a = new AssetEntity();
        a.assetTag = tag; a.schoolId = school; a.title = title; a.category = "textbook";
        return a;
    }

    @Test public void admin_creates_then_updates_produces_versions_and_diff() {
        UserEntity admin = TestFactory.admin(db);
        Result<AssetEntity> first = uc.upsert(admin, input("A-1", "school-a", "Algebra I"));
        assertTrue(first.ok);
        assertEquals(1, first.data.versionNo);

        AssetEntity edit = first.data;
        edit.title = "Algebra I (2nd ed)";
        Result<AssetEntity> second = uc.upsert(admin, edit);
        assertTrue(second.ok);
        assertEquals(2, second.data.versionNo);

        List<AssetVersionEntity> versions = db.assets().versions(second.data.id);
        assertEquals(2, versions.size());
        assertTrue(versions.get(1).diffSummary.contains("title"));
    }

    @Test public void duplicate_tag_plus_school_rejected() {
        UserEntity admin = TestFactory.admin(db);
        assertTrue(uc.upsert(admin, input("DUP", "school-a", "X")).ok);
        Result<AssetEntity> dup = uc.upsert(admin, input("DUP", "school-a", "Y"));
        assertFalse(dup.ok);
        assertEquals(ErrorCodes.UNIQUE_VIOLATION, dup.error.code);
    }

    @Test public void missingRequiredFields_rejected() {
        UserEntity admin = TestFactory.admin(db);
        AssetEntity a = new AssetEntity();
        a.assetTag = ""; a.schoolId = "school-a"; a.title = "t"; a.category = "textbook";
        Result<AssetEntity> r = uc.upsert(admin, a);
        assertFalse(r.ok);
        assertEquals(ErrorCodes.VALIDATION, r.error.code);
    }

    @Test public void lifecycleTransitions_enforceStateMachine() {
        UserEntity admin = TestFactory.admin(db);
        Result<AssetEntity> r = uc.upsert(admin, input("L-1", "school-a", "T"));
        assertTrue(uc.transitionLifecycle(admin, r.data.id, "listed").ok);
        assertTrue(uc.transitionLifecycle(admin, r.data.id, "delisted").ok);
        Result<AssetEntity> bad = uc.transitionLifecycle(admin, r.data.id, "draft");
        assertFalse(bad.ok);
        assertEquals(ErrorCodes.INVALID_STATE, bad.error.code);
    }

    @Test public void crossSchool_nonAdminEdit_denied() {
        UserEntity admin = TestFactory.admin(db);
        UserEntity teacher = TestFactory.teacher(db, "school-a", "dept-1");
        Result<AssetEntity> own = uc.upsert(teacher, input("T-1", "school-a", "Own"));
        assertTrue(own.ok);
        Result<AssetEntity> other = uc.upsert(teacher, input("T-2", "school-b", "Other"));
        assertFalse(other.ok);
        assertEquals(ErrorCodes.SCOPE_DENIED, other.error.code);
        // admin is unrestricted:
        assertTrue(uc.upsert(admin, input("T-3", "school-b", "Other")).ok);
    }
}
