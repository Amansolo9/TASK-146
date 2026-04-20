package com.eaglepoint.campus;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.ErrorCodes;
import com.eaglepoint.campus.domain.Result;
import com.eaglepoint.campus.domain.security.Session;
import com.eaglepoint.campus.domain.usecase.LoginUseCase;
import com.eaglepoint.campus.domain.usecase.SensitiveExportUseCase;
import com.eaglepoint.campus.io.CsvAssetExporter;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Arrays;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class SensitiveExportGateTest {
    AppDatabase db;
    SensitiveExportUseCase exporter;

    @Before public void setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase.class)
                .allowMainThreadQueries().build();
        exporter = new SensitiveExportUseCase(db, new CsvAssetExporter(db));
    }
    @After public void tearDown() { db.close(); Session.clear(); }

    @Test public void nonAdmin_denied() {
        UserEntity student = TestFactory.student(db, "school-a");
        Result<?> r = exporter.exportAssetsEncrypted(student, null, "school-a",
                Arrays.asList("id"), false, "passw0rd".toCharArray());
        assertFalse(r.ok);
        assertEquals(ErrorCodes.ADMIN_ONLY, r.error.code);
    }

    @Test public void admin_withoutFreshReauth_denied() {
        UserEntity admin = TestFactory.admin(db);
        Session.set(admin);
        Result<?> r = exporter.exportAssetsEncrypted(admin, null, "school-a",
                Arrays.asList("id"), false, "passw0rd".toCharArray());
        assertFalse(r.ok);
        assertEquals(ErrorCodes.REAUTH_REQUIRED, r.error.code);
    }

    @Test public void admin_withFreshReauth_butWeakPassphrase_denied() {
        UserEntity admin = TestFactory.admin(db);
        Session.set(admin);
        new LoginUseCase(db.users()).reauthenticateAdmin("pw12345678");
        Result<?> r = exporter.exportAssetsEncrypted(admin, null, "school-a",
                Arrays.asList("id"), false, "short".toCharArray());
        assertFalse(r.ok);
        assertEquals(ErrorCodes.VALIDATION, r.error.code);
    }
}
