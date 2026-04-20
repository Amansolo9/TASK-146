package com.eaglepoint.campus;

import android.database.Cursor;

import androidx.room.Room;
import androidx.sqlite.db.SimpleSQLiteQuery;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.domain.usecase.SpaceHistoryRecorder;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class SpaceHistoryRecorderTest {
    AppDatabase db;

    @Before public void setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase.class)
                .allowMainThreadQueries().build();
    }
    @After public void tearDown() { db.close(); }

    @Test public void systemActor_usedWhenActorIsNull() {
        SpaceHistoryRecorder.record(db, "sp1", "reserved", "available", null, "timeout", 1L);
        Cursor c = db.query(new SimpleSQLiteQuery(
                "SELECT operatorUserId FROM space_status_history WHERE spaceId='sp1'"));
        try {
            assertTrue(c.moveToNext());
            assertEquals(SpaceHistoryRecorder.SYSTEM_ACTOR_MARK, c.getString(0));
        } finally { c.close(); }
    }

    @Test public void actorIdUsedWhenProvided() {
        SpaceHistoryRecorder.record(db, "sp2", "available", "reserved", "user-42", "create", 2L);
        Cursor c = db.query(new SimpleSQLiteQuery(
                "SELECT operatorUserId, oldStatus, newStatus FROM space_status_history WHERE spaceId='sp2'"));
        try {
            assertTrue(c.moveToNext());
            assertEquals("user-42", c.getString(0));
            assertEquals("available", c.getString(1));
            assertEquals("reserved", c.getString(2));
        } finally { c.close(); }
    }

    @Test public void noop_whenSpaceIdNull() {
        SpaceHistoryRecorder.record(db, null, "a", "b", "u", "r", 1L);
        Cursor c = db.query(new SimpleSQLiteQuery("SELECT COUNT(*) FROM space_status_history"));
        try { assertTrue(c.moveToNext()); assertEquals(0, c.getInt(0)); } finally { c.close(); }
    }
}
