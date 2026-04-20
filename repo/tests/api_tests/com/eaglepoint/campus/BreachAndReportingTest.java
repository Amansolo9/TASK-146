package com.eaglepoint.campus;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.AssetEntity;
import com.eaglepoint.campus.data.entity.ReservationEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.Result;
import com.eaglepoint.campus.domain.security.ScopePolicy;
import com.eaglepoint.campus.domain.usecase.CancelReservationUseCase;
import com.eaglepoint.campus.domain.usecase.ConfirmReservationUseCase;
import com.eaglepoint.campus.domain.usecase.CreateReservationUseCase;
import com.eaglepoint.campus.domain.usecase.ReportUseCase;
import com.eaglepoint.campus.domain.usecase.ReservationQueryUseCase;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.List;
import java.util.UUID;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class BreachAndReportingTest {
    AppDatabase db;
    ScopePolicy scope;
    UserEntity student;

    @Before public void setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase.class)
                .allowMainThreadQueries().build();
        AppDatabase.setForTest(db);
        scope = new ScopePolicy(db.users());
        student = TestFactory.student(db, "school-a");
        TestFactory.seedLotAndSpace(db, "school-a", "lot1", "sp1");
    }
    @After public void tearDown() { db.close(); }

    @Test public void lateCancel_setsBreachFlagAndStaysCanceled() {
        CreateReservationUseCase.Input in = TestFactory.futureInput("sp1", "school-a");
        in.startTime = System.currentTimeMillis() + 30_000; in.endTime = in.startTime + 3600_000;
        Result<ReservationEntity> r = new CreateReservationUseCase(db, scope).run(student, in);
        assertTrue(r.ok);
        new ConfirmReservationUseCase(db, scope).run(student, r.data.confirmationToken);
        Result<ReservationEntity> cx = new CancelReservationUseCase(db, scope).run(student, r.data.id, "late");
        assertTrue(cx.ok);

        ReservationEntity after = db.reservations().findById(r.data.id);
        assertEquals("canceled", after.state);
        assertTrue("breachFlag must be set on late cancel", after.breachFlag);

        // Filter chip should surface it
        List<ReservationEntity> breachRows = db.reservations().pageBreach(null, 1, 100, 0);
        assertEquals(1, breachRows.size());
        assertEquals(1, db.reservations().countBreach(null));
    }

    @Test public void reservationList_breachFilter_routesToBreachFlag() {
        CreateReservationUseCase.Input in = TestFactory.futureInput("sp1", "school-a");
        in.startTime = System.currentTimeMillis() + 30_000; in.endTime = in.startTime + 3600_000;
        Result<ReservationEntity> late = new CreateReservationUseCase(db, scope).run(student, in);
        new ConfirmReservationUseCase(db, scope).run(student, late.data.confirmationToken);
        assertTrue(new CancelReservationUseCase(db, scope).run(student, late.data.id, "late").ok);

        CreateReservationUseCase.Input in2 = TestFactory.futureInput("sp1", "school-a");
        in2.startTime = System.currentTimeMillis() + 7200_000; in2.endTime = in2.startTime + 3600_000;
        Result<ReservationEntity> fine = new CreateReservationUseCase(db, scope).run(student, in2);
        new ConfirmReservationUseCase(db, scope).run(student, fine.data.confirmationToken);
        assertTrue(new CancelReservationUseCase(db, scope).run(student, fine.data.id, "fine").ok);

        ReservationQueryUseCase.Filter f = new ReservationQueryUseCase.Filter();
        f.state = "breach";
        List<ReservationEntity> rows = new ReservationQueryUseCase(db, scope).list(student, f);
        assertEquals(1, rows.size());
        assertEquals(late.data.id, rows.get(0).id);
        assertTrue(rows.get(0).breachFlag);
        assertEquals("canceled", rows.get(0).state);
    }

    @Test public void nonLateCancel_noBreachFlag() {
        CreateReservationUseCase.Input in = TestFactory.futureInput("sp1", "school-a");
        Result<ReservationEntity> r = new CreateReservationUseCase(db, scope).run(student, in);
        new ConfirmReservationUseCase(db, scope).run(student, r.data.confirmationToken);
        Result<ReservationEntity> cx = new CancelReservationUseCase(db, scope).run(student, r.data.id, "early");
        assertTrue(cx.ok);
        assertFalse(db.reservations().findById(r.data.id).breachFlag);
        assertEquals(0, db.reservations().countBreach(null));
    }

    // ── Fuzzy reporting ───────────────────────────────
    private void seedReservationWithAssetTitle(String title) {
        AssetEntity a = new AssetEntity();
        a.id = UUID.randomUUID().toString();
        a.assetTag = title.substring(0, Math.min(3, title.length())).toUpperCase();
        a.schoolId = "school-a"; a.title = title; a.category = "textbook";
        a.createdAt = System.currentTimeMillis(); a.updatedAt = a.createdAt;
        db.assets().insert(a);
        ReservationEntity r = new ReservationEntity();
        r.id = UUID.randomUUID().toString();
        r.requesterUserId = student.id; r.schoolId = "school-a";
        r.reservationType = "asset"; r.state = "draft";
        r.startTime = System.currentTimeMillis() - 1000; r.endTime = r.startTime + 3600_000;
        r.confirmationToken = UUID.randomUUID().toString();
        r.resourceType = "asset"; r.resourceId = a.id;
        r.createdAt = System.currentTimeMillis(); r.updatedAt = r.createdAt;
        db.reservations().insert(r);
    }

    @Test public void fuzzyReport_matchesTypoInAssetTitle() {
        seedReservationWithAssetTitle("Algebra Textbook");
        seedReservationWithAssetTitle("Biology Lab Kit");
        ReportUseCase uc = new ReportUseCase(db, scope);
        ReportUseCase.Query q = new ReportUseCase.Query();
        q.titleLike = "algbra"; q.fuzzy = true;
        Result<List<ReportUseCase.Row>> res = uc.run(student, q);
        assertTrue(res.ok);
        assertEquals(1, res.data.size());
    }

    @Test public void exactReport_requiresContainsMatch() {
        seedReservationWithAssetTitle("Algebra Textbook");
        ReportUseCase uc = new ReportUseCase(db, scope);
        ReportUseCase.Query q = new ReportUseCase.Query();
        q.titleLike = "algbra"; q.fuzzy = false;
        Result<List<ReportUseCase.Row>> res = uc.run(student, q);
        assertTrue(res.ok);
        assertEquals(0, res.data.size());
    }

    @Test public void fuzzyReport_scopeFilterStillApplies() {
        seedReservationWithAssetTitle("Algebra Textbook");
        // student's schoolReadFilter restricts to school-a; a reservation in school-b must not leak
        AssetEntity a2 = new AssetEntity();
        a2.id = UUID.randomUUID().toString();
        a2.assetTag = "OTH"; a2.schoolId = "school-b"; a2.title = "Algebra Vol 2"; a2.category = "textbook";
        a2.createdAt = System.currentTimeMillis(); a2.updatedAt = a2.createdAt;
        db.assets().insert(a2);
        ReservationEntity r = new ReservationEntity();
        r.id = UUID.randomUUID().toString();
        r.requesterUserId = student.id; r.schoolId = "school-b";
        r.reservationType = "asset"; r.state = "draft";
        r.startTime = System.currentTimeMillis() - 1000; r.endTime = r.startTime + 3600_000;
        r.confirmationToken = UUID.randomUUID().toString();
        r.resourceType = "asset"; r.resourceId = a2.id;
        r.createdAt = System.currentTimeMillis(); r.updatedAt = r.createdAt;
        db.reservations().insert(r);

        ReportUseCase uc = new ReportUseCase(db, scope);
        ReportUseCase.Query q = new ReportUseCase.Query();
        q.titleLike = "algbra"; q.fuzzy = true;
        Result<List<ReportUseCase.Row>> res = uc.run(student, q);
        assertTrue(res.ok);
        for (ReportUseCase.Row row : res.data) assertEquals("school-a", row.r.schoolId);
    }
}
