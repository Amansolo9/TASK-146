package com.eaglepoint.campus.work;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.eaglepoint.campus.CampusApp;
import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.AuditLogEntity;

import java.util.ArrayList;
import java.util.List;

/**
 * Marks audit entries older than 90 days as 'compacted' while preserving the row. We do not delete:
 * traceability is preserved and compacted flag indicates summary-only records (see ASSUMPTIONS.md).
 * Emits structured telemetry on each run for parity with other workers.
 */
public class AuditCompactionWorker extends Worker {
    private static final String OP = "audit_compaction";
    private static final String NAME = "AuditCompactionWorker";

    public AuditCompactionWorker(@NonNull Context ctx, @NonNull WorkerParameters p) { super(ctx, p); }

    @NonNull @Override public Result doWork() {
        long started = System.currentTimeMillis();
        int processed = 0;
        try {
            AppDatabase db = CampusApp.get().db();
            long cutoff = started - 90L * 24 * 60 * 60 * 1000;
            List<AuditLogEntity> batch;
            while (!(batch = db.governance().compactible(cutoff, 500)).isEmpty()) {
                List<String> ids = new ArrayList<>(batch.size());
                for (AuditLogEntity a : batch) ids.add(a.id);
                db.governance().markCompacted(ids);
                processed += ids.size();
            }
            WorkerTelemetry.success(NAME, OP, System.currentTimeMillis() - started, processed);
            return Result.success();
        } catch (Throwable t) {
            WorkerTelemetry.failure(NAME, OP, t);
            return Result.retry();
        }
    }
}
