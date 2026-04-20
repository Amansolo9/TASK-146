package com.eaglepoint.campus.work;

import android.util.Log;

import com.eaglepoint.campus.CampusApp;
import com.eaglepoint.campus.data.entity.AuditLogEntity;

import java.util.UUID;

/**
 * Structured, non-sensitive worker telemetry. Records class of error and op-context only —
 * no payload data, no passphrases, no identifiers of private records.
 */
public final class WorkerTelemetry {
    private static final String TAG = "CampusWorker";

    public static void success(String worker, String op, long durMs, int processed) {
        Log.i(TAG, worker + " op=" + op + " status=ok durMs=" + durMs + " processed=" + processed);
        audit(worker, "success", "op=" + op + ";processed=" + processed + ";durMs=" + durMs);
    }

    public static void failure(String worker, String op, Throwable t) {
        String cls = t == null ? "unknown" : t.getClass().getName();
        String code = t == null ? "unknown" : safeCode(t.getMessage());
        Log.w(TAG, worker + " op=" + op + " status=retry cause=" + cls + " code=" + code);
        audit(worker, "retry", "op=" + op + ";cause=" + cls + ";code=" + code);
    }

    private static String safeCode(String msg) {
        if (msg == null) return "unknown";
        // keep letters/digits/_ only and cap length — strip any potentially sensitive content.
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(msg.length(), 48); i++) {
            char c = msg.charAt(i);
            if (Character.isLetterOrDigit(c) || c == '_' || c == '-') sb.append(c); else sb.append('.');
        }
        return sb.toString();
    }

    private static void audit(String worker, String status, String summary) {
        try {
            AuditLogEntity a = new AuditLogEntity();
            a.id = UUID.randomUUID().toString();
            a.entityType = "worker";
            a.entityId = worker;
            a.actionType = status;
            a.afterSummary = summary;
            a.createdAt = System.currentTimeMillis();
            CampusApp.get().db().governance().insertAudit(a);
        } catch (Throwable ignore) { /* never mask worker results */ }
    }

    private WorkerTelemetry() {}
}
