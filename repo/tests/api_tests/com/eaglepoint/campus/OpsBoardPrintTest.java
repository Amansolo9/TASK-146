package com.eaglepoint.campus;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.OperationTaskEntity;
import com.eaglepoint.campus.data.entity.PrintJobEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.Result;
import com.eaglepoint.campus.domain.usecase.OpsBoardUseCase;
import com.eaglepoint.campus.print.PrintQueueService;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class OpsBoardPrintTest {
    AppDatabase db;
    UserEntity admin;
    OpsBoardUseCase board;
    PrintQueueService pq;

    @Before public void setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase.class)
                .allowMainThreadQueries().build();
        admin = TestFactory.admin(db);
        pq = new PrintQueueService(db, (id, t) -> new com.eaglepoint.campus.print.PrinterAdapter() {
            @Override public boolean isAvailable() { return true; }
            @Override public boolean print(byte[] payload) { return true; }
        });
        board = new OpsBoardUseCase(db, (idem, taskId, payloadRef) ->
                pq.enqueue(idem, "printer-x", "bluetooth", payloadRef, taskId, null));
    }
    @After public void tearDown() { db.close(); }

    @Test public void fireAction_enqueuesPrintJob_idempotently() {
        Result<OperationTaskEntity> t = board.create(admin, "kitchen", 1, 1, null, "Ticket 1", "school-a", null, null);
        assertTrue(t.ok);
        // queued -> fire (prints)
        Result<OperationTaskEntity> r1 = board.transition(admin, t.data.id, "fire");
        assertTrue(r1.ok);
        PrintJobEntity j1 = db.printing().findByIdemKey("task:" + t.data.id + ":fire");
        assertNotNull(j1);
        // fire -> rush (prints separately)
        Result<OperationTaskEntity> r2 = board.transition(admin, t.data.id, "rush");
        assertTrue(r2.ok);
        PrintJobEntity j2 = db.printing().findByIdemKey("task:" + t.data.id + ":rush");
        assertNotNull(j2);
        assertNotEquals(j1.id, j2.id);
    }

    @Test public void holdAction_doesNotEnqueuePrint() {
        Result<OperationTaskEntity> t = board.create(admin, "kitchen", 1, 1, null, "Ticket 2", "school-a", null, null);
        Result<OperationTaskEntity> r = board.transition(admin, t.data.id, "hold");
        assertTrue(r.ok);
        assertNull(db.printing().findByIdemKey("task:" + t.data.id + ":hold"));
    }
}
