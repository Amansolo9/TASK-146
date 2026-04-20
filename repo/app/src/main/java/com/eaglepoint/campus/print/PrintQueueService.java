package com.eaglepoint.campus.print;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.AuditLogEntity;
import com.eaglepoint.campus.data.entity.PrintJobEntity;
import com.eaglepoint.campus.domain.ErrorCodes;
import com.eaglepoint.campus.domain.Result;

import java.util.List;
import java.util.UUID;

/**
 * Local print queue with retry/backoff. Max 5 attempts, exponential backoff.
 * Idempotent enqueue via idempotencyKey.
 */
public class PrintQueueService {
    public static final int MAX_ATTEMPTS = 5;

    public interface AdapterFactory { PrinterAdapter adapterFor(String printerId, String connectionType); }

    private final AppDatabase db;
    private final AdapterFactory factory;

    public PrintQueueService(AppDatabase db, AdapterFactory factory) { this.db = db; this.factory = factory; }

    public Result<PrintJobEntity> enqueue(String idemKey, String printerId, String connectionType,
                                          String payloadRef, String taskId, String reservationId) {
        if (idemKey == null || idemKey.isEmpty() || payloadRef == null)
            return Result.err(ErrorCodes.VALIDATION, "idempotencyKey and payload required");
        if (!"bluetooth".equals(connectionType) && !"usb".equals(connectionType))
            return Result.err(ErrorCodes.VALIDATION, "printer must be bluetooth or usb");
        PrintJobEntity existing = db.printing().findByIdemKey(idemKey);
        if (existing != null) return Result.ok(existing, existing.id);
        PrintJobEntity j = new PrintJobEntity();
        j.id = UUID.randomUUID().toString();
        j.idempotencyKey = idemKey;
        j.printerId = printerId;
        j.printerType = connectionType;
        j.payloadRef = payloadRef;
        j.taskId = taskId;
        j.reservationId = reservationId;
        j.status = "queued";
        j.attemptCount = 0;
        j.nextRetryAt = System.currentTimeMillis();
        j.createdAt = j.nextRetryAt;
        j.updatedAt = j.nextRetryAt;
        db.printing().insert(j);
        return Result.ok(j, j.id);
    }

    /** Drains due jobs once; called by worker. */
    public int pumpOnce(PayloadLoader loader) {
        long now = System.currentTimeMillis();
        List<PrintJobEntity> due = db.printing().dueJobs(now);
        int processed = 0;
        for (PrintJobEntity j : due) {
            attempt(j, loader);
            processed++;
        }
        return processed;
    }

    public interface PayloadLoader { byte[] load(String payloadRef) throws Exception; }

    private void attempt(PrintJobEntity j, PayloadLoader loader) {
        long now = System.currentTimeMillis();
        db.printing().updateRetry(j.id, "printing", j.attemptCount, j.nextRetryAt, now);
        boolean ok = false;
        String failReason = null;
        try {
            PrinterAdapter adapter = factory.adapterFor(j.printerId, j.printerType);
            if (adapter == null || !adapter.isAvailable()) throw new IllegalStateException(ErrorCodes.PRINTER_UNAVAILABLE);
            byte[] payload = loader.load(j.payloadRef);
            ok = adapter.print(payload);
        } catch (Exception e) {
            failReason = e.getMessage();
        }
        int attempts = j.attemptCount + 1;
        if (ok) {
            db.printing().updateRetry(j.id, "printed", attempts, 0, now);
            audit(j, "printed", null);
        } else if (attempts >= MAX_ATTEMPTS) {
            db.printing().updateRetry(j.id, "abandoned", attempts, 0, now);
            audit(j, "abandoned", failReason);
        } else {
            long backoffMs = (long) Math.pow(2, attempts) * 30_000L; // 60s,120s,240s,480s,960s
            db.printing().updateRetry(j.id, "failed", attempts, now + backoffMs, now);
            audit(j, "failed", failReason);
        }
    }

    private void audit(PrintJobEntity j, String action, String reason) {
        AuditLogEntity a = new AuditLogEntity();
        a.id = UUID.randomUUID().toString();
        a.entityType = "print_job"; a.entityId = j.id;
        a.actionType = action;
        a.afterSummary = reason;
        a.createdAt = System.currentTimeMillis();
        db.governance().insertAudit(a);
    }
}
