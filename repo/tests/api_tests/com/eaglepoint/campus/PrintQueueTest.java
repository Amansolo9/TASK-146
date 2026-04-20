package com.eaglepoint.campus;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.PrintJobEntity;
import com.eaglepoint.campus.domain.Result;
import com.eaglepoint.campus.print.PrintQueueService;
import com.eaglepoint.campus.print.PrinterAdapter;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class PrintQueueTest {
    AppDatabase db;

    @Before public void setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase.class)
                .allowMainThreadQueries().build();
    }
    @After public void tearDown() { db.close(); }

    @Test public void idempotentEnqueue_returnsSameJob() {
        PrintQueueService svc = new PrintQueueService(db, (id, t) -> alwaysOk(null));
        Result<PrintJobEntity> a = svc.enqueue("k1","p","bluetooth","payload", null, null);
        Result<PrintJobEntity> b = svc.enqueue("k1","p","bluetooth","payload", null, null);
        assertTrue(a.ok); assertTrue(b.ok);
        assertEquals(a.data.id, b.data.id);
    }

    @Test public void abandonsAfterFiveFailures() {
        PrintQueueService svc = new PrintQueueService(db, (id, t) -> alwaysFail());
        Result<PrintJobEntity> r = svc.enqueue("k2","p","bluetooth","payload", null, null);
        assertTrue(r.ok);
        for (int i = 0; i < 5; i++) {
            PrintJobEntity j = db.printing().findById(r.data.id);
            db.printing().updateRetry(r.data.id, j.status, j.attemptCount, 0L, System.currentTimeMillis());
            svc.pumpOnce(ref -> new byte[]{1});
        }
        PrintJobEntity done = db.printing().findById(r.data.id);
        assertEquals(5, done.attemptCount);
        assertEquals("abandoned", done.status);
    }

    @Test public void successfulPump_marksPrinted() {
        AtomicInteger calls = new AtomicInteger();
        PrintQueueService svc = new PrintQueueService(db, (id, t) -> alwaysOk(calls));
        Result<PrintJobEntity> r = svc.enqueue("k3","p","usb","payload", null, null);
        svc.pumpOnce(ref -> new byte[]{1});
        PrintJobEntity j = db.printing().findById(r.data.id);
        assertEquals("printed", j.status);
        assertEquals(1, calls.get());
    }

    @Test public void rejectsUnsupportedConnectionType() {
        PrintQueueService svc = new PrintQueueService(db, (id, t) -> alwaysOk(null));
        Result<PrintJobEntity> r = svc.enqueue("k4","p","lpd","payload", null, null);
        assertFalse(r.ok);
    }

    private PrinterAdapter alwaysOk(AtomicInteger counter) {
        return new PrinterAdapter() {
            @Override public boolean isAvailable() { return true; }
            @Override public boolean print(byte[] payload) {
                if (counter != null) counter.incrementAndGet();
                return true;
            }
        };
    }
    private PrinterAdapter alwaysFail() {
        return new PrinterAdapter() {
            @Override public boolean isAvailable() { return true; }
            @Override public boolean print(byte[] payload) { throw new RuntimeException("fail"); }
        };
    }
}
