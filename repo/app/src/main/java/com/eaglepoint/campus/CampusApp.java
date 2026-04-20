package com.eaglepoint.campus;

import android.app.Application;

import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.domain.security.PasswordHasher;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.data.entity.ChargebackRuleEntity;
import com.eaglepoint.campus.work.AuditCompactionWorker;
import com.eaglepoint.campus.work.PrintRetryWorker;
import com.eaglepoint.campus.work.ReconciliationWorker;
import com.eaglepoint.campus.work.ReservationTimeoutWorker;

import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class CampusApp extends Application {
    private static CampusApp INSTANCE;
    private final ExecutorService io = Executors.newFixedThreadPool(4);

    @Override public void onCreate() {
        super.onCreate();
        INSTANCE = this;
        io.execute(this::seedIfEmpty);
        scheduleWorkers();
    }

    public static CampusApp get() { return INSTANCE; }
    public ExecutorService io() { return io; }
    public AppDatabase db() { return AppDatabase.get(this); }

    private void seedIfEmpty() {
        AppDatabase db = db();
        seedDemoUser(db, "admin", "admin", "ADMINISTRATOR", null, null);
        seedDemoUser(db, "teacher", "teacher", "TEACHER", "school-a", "dept-1");
        seedDemoUser(db, "counselor", "counselor", "COUNSELOR", "school-a", "dept-1");
        seedDemoUser(db, "student", "student", "STUDENT", "school-a", null);
        if (db.parking().defaultActiveRule() == null) {
            ChargebackRuleEntity r = new ChargebackRuleEntity();
            r.id = "default";
            r.name = "Standard";
            r.freeMinutes = 30;
            r.hourlyRateUsd = 2.00;
            r.activeFlag = true;
            db.parking().insertChargeback(r);
        }
    }

    private static void seedDemoUser(AppDatabase db, String username, String pw, String role,
                                     String schoolId, String departmentId) {
        if (db.users().findByUsername(username) != null) return;
        UserEntity u = new UserEntity();
        u.id = UUID.randomUUID().toString();
        u.username = username;
        u.passwordHash = PasswordHasher.hash(pw);
        u.role = role;
        u.status = "ACTIVE";
        u.schoolId = schoolId;
        u.departmentId = departmentId;
        u.createdAt = System.currentTimeMillis();
        db.users().insert(u);
    }

    private void scheduleWorkers() {
        WorkManager wm = WorkManager.getInstance(this);
        Constraints chargingIdle = new Constraints.Builder()
                .setRequiresCharging(true).setRequiresDeviceIdle(true)
                .setRequiredNetworkType(NetworkType.NOT_REQUIRED).build();
        Constraints any = new Constraints.Builder().build();

        wm.enqueueUniquePeriodicWork("res_timeout",
            ExistingPeriodicWorkPolicy.KEEP,
            new PeriodicWorkRequest.Builder(ReservationTimeoutWorker.class, 15, TimeUnit.MINUTES)
                .setConstraints(any).build());
        wm.enqueueUniquePeriodicWork("print_retry",
            ExistingPeriodicWorkPolicy.KEEP,
            new PeriodicWorkRequest.Builder(PrintRetryWorker.class, 15, TimeUnit.MINUTES).build());
        wm.enqueueUniquePeriodicWork("reconcile",
            ExistingPeriodicWorkPolicy.KEEP,
            new PeriodicWorkRequest.Builder(ReconciliationWorker.class, 6, TimeUnit.HOURS)
                .setConstraints(chargingIdle).build());
        wm.enqueueUniquePeriodicWork("audit_compact",
            ExistingPeriodicWorkPolicy.KEEP,
            new PeriodicWorkRequest.Builder(AuditCompactionWorker.class, 1, TimeUnit.DAYS)
                .setConstraints(chargingIdle).build());
    }
}
