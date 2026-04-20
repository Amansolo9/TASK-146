package com.eaglepoint.campus.work;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.eaglepoint.campus.CampusApp;
import com.eaglepoint.campus.print.DefaultPrinterFactory;
import com.eaglepoint.campus.print.PrintQueueService;

import java.io.File;
import java.nio.file.Files;

public class PrintRetryWorker extends Worker {
    public PrintRetryWorker(@NonNull Context ctx, @NonNull WorkerParameters p) { super(ctx, p); }

    @NonNull @Override public Result doWork() {
        Context ctx = getApplicationContext();
        long start = System.currentTimeMillis();
        PrintQueueService svc = new PrintQueueService(CampusApp.get().db(),
                new DefaultPrinterFactory(ctx, CampusApp.get().db()));
        try {
            int n = svc.pumpOnce(ref -> {
                File f = new File(ref);
                return f.exists() ? Files.readAllBytes(f.toPath()) : ref.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            });
            WorkerTelemetry.success("PrintRetryWorker", "pump", System.currentTimeMillis() - start, n);
            return Result.success();
        } catch (Throwable t) {
            WorkerTelemetry.failure("PrintRetryWorker", "pump", t);
            return Result.retry();
        }
    }
}
