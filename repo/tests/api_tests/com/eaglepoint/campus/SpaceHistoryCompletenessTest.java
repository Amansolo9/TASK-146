package com.eaglepoint.campus;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.ReservationEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.Result;
import com.eaglepoint.campus.domain.security.ScopePolicy;
import com.eaglepoint.campus.domain.usecase.CancelReservationUseCase;
import com.eaglepoint.campus.domain.usecase.CheckInOutUseCase;
import com.eaglepoint.campus.domain.usecase.ConfirmReservationUseCase;
import com.eaglepoint.campus.domain.usecase.CreateReservationUseCase;
import com.eaglepoint.campus.domain.usecase.ReservationTimeoutEnforcer;
import com.eaglepoint.campus.domain.usecase.SpaceStatusUseCase;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import androidx.sqlite.db.SimpleSQLiteQuery;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

/** Every parking space status transition must show up in space_status_history. */
@RunWith(AndroidJUnit4.class)
public class SpaceHistoryCompletenessTest {
    AppDatabase db;
    ScopePolicy scope;
    UserEntity student;
    UserEntity admin;

    @Before public void setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase.class)
                .allowMainThreadQueries().build();
        scope = new ScopePolicy(db.users());
        student = TestFactory.student(db, "school-a");
        admin = TestFactory.admin(db);
    }
    @After public void tearDown() { db.close(); }

    private List<String[]> historyFor(String spaceId) {
        android.database.Cursor c = db.query(new SimpleSQLiteQuery(
                "SELECT oldStatus, newStatus, operatorUserId FROM space_status_history WHERE spaceId = '" + spaceId + "' ORDER BY createdAt"));
        List<String[]> rows = new ArrayList<>();
        try {
            while (c.moveToNext()) rows.add(new String[]{ c.getString(0), c.getString(1), c.getString(2) });
        } finally { c.close(); }
        return rows;
    }

    @Test public void createCheckInOut_writesHistoryForEachStep() {
        TestFactory.seedLotAndSpace(db, "school-a", "lot1", "sp1");
        Result<ReservationEntity> r = new CreateReservationUseCase(db, scope)
                .run(student, TestFactory.futureInput("sp1", "school-a"));
        new ConfirmReservationUseCase(db, scope).run(student, r.data.confirmationToken);
        CheckInOutUseCase cio = new CheckInOutUseCase(db, scope);
        cio.checkIn(student, r.data.id);
        cio.checkOut(student, r.data.id);

        List<String[]> rows = historyFor("sp1");
        assertEquals(3, rows.size());
        assertArrayEquals(new String[]{"available","reserved", student.id}, rows.get(0));
        assertArrayEquals(new String[]{"reserved","occupied", student.id}, rows.get(1));
        assertArrayEquals(new String[]{"occupied","available", student.id}, rows.get(2));
    }

    @Test public void cancel_writesReleaseHistory() {
        TestFactory.seedLotAndSpace(db, "school-a", "lot1", "sp1");
        Result<ReservationEntity> r = new CreateReservationUseCase(db, scope)
                .run(student, TestFactory.futureInput("sp1", "school-a"));
        new CancelReservationUseCase(db, scope).run(student, r.data.id, "oops");
        List<String[]> rows = historyFor("sp1");
        assertEquals(2, rows.size());
        assertArrayEquals(new String[]{"reserved","available", student.id}, rows.get(1));
    }

    @Test public void timeout_writesSystemHistory() {
        TestFactory.seedLotAndSpace(db, "school-a", "lot1", "sp1");
        CreateReservationUseCase.Input in = TestFactory.futureInput("sp1", "school-a");
        in.startTime = System.currentTimeMillis() - 30 * 60_000;
        in.endTime = in.startTime + 60 * 60_000;
        Result<ReservationEntity> r = new CreateReservationUseCase(db, scope).run(student, in);
        new ConfirmReservationUseCase(db, scope).run(student, r.data.confirmationToken);
        new ReservationTimeoutEnforcer(db).runOnce(System.currentTimeMillis());

        List<String[]> rows = historyFor("sp1");
        assertEquals(2, rows.size());
        assertArrayEquals(new String[]{"reserved","available", "system"}, rows.get(1));
    }

    @Test public void adminManualTransition_writesHistory() {
        TestFactory.seedLotAndSpace(db, "school-a", "lot1", "sp1");
        assertTrue(new SpaceStatusUseCase(db).transition(admin, "sp1", "unavailable").ok);
        List<String[]> rows = historyFor("sp1");
        assertEquals(1, rows.size());
        assertArrayEquals(new String[]{"available","unavailable", admin.id}, rows.get(0));
    }
}
