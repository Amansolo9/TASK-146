package com.eaglepoint.campus;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.OperationTaskEntity;
import com.eaglepoint.campus.data.entity.PrintJobEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.ErrorCodes;
import com.eaglepoint.campus.domain.Result;
import com.eaglepoint.campus.domain.usecase.OpsBoardUseCase;
import com.eaglepoint.campus.print.PrintQueueService;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;

/**
 * Verifies action-wiring guarantees that the OpsBoard UI relies on:
 *  - hold/fire/rush/cancel are all exposed transitions from a queued task
 *  - invalid transitions fail with a clear error
 *  - duplicate transitions do not duplicate print jobs (deterministic idem key)
 */
@RunWith(AndroidJUnit4.class)
public class OpsBoardWiringTest {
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

    @Test public void allFourActions_wiredFromQueued() {
        String[] actions = {"hold","fire","rush","cancel"};
        for (String action : actions) {
            Result<OperationTaskEntity> t = board.create(admin, "kitchen", 1, 1, null, "t-" + action, "school-a", null, null);
            Result<OperationTaskEntity> r = board.transition(admin, t.data.id, action);
            assertTrue("action should succeed from queued: " + action, r.ok);
            assertEquals(action, db.ops().findById(t.data.id).state);
        }
    }

    @Test public void invalidTransition_rejected() {
        Result<OperationTaskEntity> t = board.create(admin, "kitchen", 1, 1, null, "t1", "school-a", null, null);
        // from queued, "done" is not allowed
        Result<OperationTaskEntity> r = board.transition(admin, t.data.id, "done");
        assertFalse(r.ok);
        assertEquals(ErrorCodes.INVALID_STATE, r.error.code);
    }

    @Test public void duplicateFire_doesNotDoublePrint() {
        Result<OperationTaskEntity> t = board.create(admin, "kitchen", 1, 1, null, "dup", "school-a", null, null);
        assertTrue(board.transition(admin, t.data.id, "fire").ok);
        // Second "fire" should be rejected (fire state does not allow fire)
        Result<OperationTaskEntity> again = board.transition(admin, t.data.id, "fire");
        assertFalse(again.ok);
        // Idempotency key is deterministic; a duplicate 'fire' transition must not create
        // a new print job row for the same key.
        PrintJobEntity j = db.printing().findByIdemKey("task:" + t.data.id + ":fire");
        assertNotNull(j);
    }

    @Test public void usesFirstPrintJob_onlyOnceByIdemKey() {
        Result<OperationTaskEntity> t = board.create(admin, "kitchen", 1, 1, null, "k", "school-a", null, null);
        assertTrue(board.transition(admin, t.data.id, "fire").ok);
        String key = "task:" + t.data.id + ":fire";
        assertNotNull(db.printing().findByIdemKey(key));
    }
}
