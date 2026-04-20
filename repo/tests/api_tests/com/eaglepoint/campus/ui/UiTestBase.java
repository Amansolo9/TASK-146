package com.eaglepoint.campus.ui;

import com.eaglepoint.campus.CampusApp;
import com.eaglepoint.campus.TestFactory;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.security.Session;

/** Shared helpers for UI tests. All tests use the real application's Room DB (no mocking). */
public final class UiTestBase {
    private UiTestBase() {}

    public static UserEntity loginAsAdmin() {
        CampusApp.get().db().clearAllTables();
        Session.clear();
        UserEntity admin = TestFactory.admin(CampusApp.get().db());
        Session.set(admin);
        return admin;
    }

    public static UserEntity loginAsStudent(String school) {
        CampusApp.get().db().clearAllTables();
        Session.clear();
        UserEntity s = TestFactory.student(CampusApp.get().db(), school);
        Session.set(s);
        return s;
    }

    public static void waitFor(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException ignored) {}
    }
}
