package com.eaglepoint.campus;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.security.ScopePolicy;
import com.eaglepoint.campus.domain.usecase.ParkingQueryUseCase;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class ParkingQueryTest {
    AppDatabase db;
    ScopePolicy scope;

    @Before public void setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase.class)
                .allowMainThreadQueries().build();
        scope = new ScopePolicy(db.users());
    }
    @After public void tearDown() { db.close(); }

    @Test public void admin_seesLotsAcrossAllSchools() {
        TestFactory.seedLotAndSpace(db, "school-a", "lotA", "spA");
        TestFactory.seedLotAndSpace(db, "school-b", "lotB", "spB");
        UserEntity admin = TestFactory.admin(db);
        List<ParkingQueryUseCase.LotSpaces> rows = new ParkingQueryUseCase(db, scope).list(admin);
        Set<String> lotIds = new HashSet<>();
        for (ParkingQueryUseCase.LotSpaces g : rows) lotIds.add(g.lot.id);
        assertTrue(lotIds.contains("lotA"));
        assertTrue(lotIds.contains("lotB"));
    }

    @Test public void nonAdmin_seesOnlyOwnSchool() {
        TestFactory.seedLotAndSpace(db, "school-a", "lotA", "spA");
        TestFactory.seedLotAndSpace(db, "school-b", "lotB", "spB");
        UserEntity student = TestFactory.student(db, "school-a");
        List<ParkingQueryUseCase.LotSpaces> rows = new ParkingQueryUseCase(db, scope).list(student);
        assertEquals(1, rows.size());
        assertEquals("lotA", rows.get(0).lot.id);
    }

    @Test public void unauthenticated_returnsEmpty() {
        assertTrue(new ParkingQueryUseCase(db, scope).list(null).isEmpty());
    }
}
