package com.eaglepoint.campus.work;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.eaglepoint.campus.CampusApp;
import com.eaglepoint.campus.domain.usecase.ReservationTimeoutEnforcer;
import com.eaglepoint.campus.domain.usecase.WorkloadSettlementUseCase;

public class ReconciliationWorker extends Worker {
    public ReconciliationWorker(@NonNull Context ctx, @NonNull WorkerParameters p) { super(ctx, p); }

    @NonNull @Override public Result doWork() {
        long start = System.currentTimeMillis();
        try {
            int t = new ReservationTimeoutEnforcer(CampusApp.get().db()).runOnce(start);
            int s = new WorkloadSettlementUseCase(CampusApp.get().db()).runOnce();
            WorkerTelemetry.success("ReconciliationWorker", "timeout+settle",
                    System.currentTimeMillis() - start, t + s);
            return Result.success();
        } catch (Throwable t) {
            WorkerTelemetry.failure("ReconciliationWorker", "timeout+settle", t);
            return Result.retry();
        }
    }
}
