package com.eaglepoint.campus.work;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.eaglepoint.campus.CampusApp;
import com.eaglepoint.campus.domain.usecase.ReservationTimeoutEnforcer;

public class ReservationTimeoutWorker extends Worker {
    public ReservationTimeoutWorker(@NonNull Context ctx, @NonNull WorkerParameters p) { super(ctx, p); }
    @NonNull @Override public Result doWork() {
        long start = System.currentTimeMillis();
        try {
            int n = new ReservationTimeoutEnforcer(CampusApp.get().db()).runOnce(start);
            WorkerTelemetry.success("ReservationTimeoutWorker", "enforce_timeout", System.currentTimeMillis() - start, n);
            return Result.success();
        } catch (Throwable t) {
            WorkerTelemetry.failure("ReservationTimeoutWorker", "enforce_timeout", t);
            return Result.retry();
        }
    }
}
