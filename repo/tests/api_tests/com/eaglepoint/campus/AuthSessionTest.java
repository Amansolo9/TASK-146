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

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class AuthSessionTest {
    AppDatabase db;
    LoginUseCase login;

    @Before public void setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase.class)
                .allowMainThreadQueries().build();
        login = new LoginUseCase(db.users());
    }
    @After public void tearDown() { db.close(); Session.clear(); }

    @Test public void invalidLogin_returnsAuthInvalid_andIncrementsFailCount() {
        UserEntity u = TestFactory.student(db, "school-a");
        Result<UserEntity> bad = login.run(u.username, "wrong-pw");
        assertFalse(bad.ok);
        assertEquals(ErrorCodes.AUTH_INVALID, bad.error.code);
        UserEntity reloaded = db.users().findById(u.id);
        assertEquals(1, reloaded.failedLoginCount);
    }

    @Test public void inactiveUser_cannotLogin() {
        UserEntity u = TestFactory.student(db, "school-a");
        u.status = "INACTIVE";
        db.users().update(u);
        Result<UserEntity> r = login.run(u.username, "pw12345678");
        assertFalse(r.ok);
        assertEquals(ErrorCodes.AUTH_INVALID, r.error.code);
    }

    @Test public void successfulLogin_setsSession_andResetsFailedCount() {
        UserEntity u = TestFactory.student(db, "school-a");
        // bump fail count first
        db.users().setFailedLoginCount(u.id, 4);
        Result<UserEntity> r = login.run(u.username, "pw12345678");
        assertTrue(r.ok);
        assertNotNull(Session.current());
        assertEquals(u.id, Session.current().id);
        assertEquals(0, db.users().findById(u.id).failedLoginCount);
    }

    @Test public void sessionReauth_isFreshFor5Min() {
        UserEntity admin = TestFactory.admin(db);
        login.run(admin.username, "pw12345678");
        assertFalse(Session.hasFreshReauth());
        Session.markReauth();
        assertTrue(Session.hasFreshReauth());
    }

    @Test public void adminReauth_rejectsBadPassword() {
        UserEntity admin = TestFactory.admin(db);
        login.run(admin.username, "pw12345678");
        Result<Boolean> bad = login.reauthenticateAdmin("wrong");
        assertFalse(bad.ok);
        assertEquals(ErrorCodes.AUTH_INVALID, bad.error.code);
    }
}
