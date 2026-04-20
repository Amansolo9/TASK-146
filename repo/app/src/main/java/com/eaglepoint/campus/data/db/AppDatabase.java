package com.eaglepoint.campus.data.db;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.eaglepoint.campus.data.dao.*;
import com.eaglepoint.campus.data.entity.*;

@Database(
    entities = {
        UserEntity.class, UserClassAssignmentEntity.class,
        ReservationEntity.class, ReservationHistoryEntity.class, ReservationLockEntity.class,
        ReservationDedupKeyEntity.class,
        ParkingLotEntity.class, ParkingSpaceEntity.class, SpaceStatusHistoryEntity.class, ChargebackRuleEntity.class,
        AssetEntity.class, AssetVersionEntity.class, ImportBatchEntity.class, ImportRowEntity.class,
        InventoryResourceEntity.class, ServiceCounterEntity.class,
        OperationTaskEntity.class, OperationTaskHistoryEntity.class,
        PrintJobEntity.class, PrinterDeviceEntity.class,
        ReportRunEntity.class, ExportJobEntity.class,
        AccountBalanceEntity.class, BreachEventEntity.class, FreezeRecordEntity.class, AuditLogEntity.class
    },
    version = 5,
    exportSchema = true
)
public abstract class AppDatabase extends RoomDatabase {
    public abstract UserDao users();
    public abstract ReservationDao reservations();
    public abstract ParkingDao parking();
    public abstract AssetDao assets();
    public abstract InventoryDao inventory();
    public abstract OpsDao ops();
    public abstract PrintDao printing();
    public abstract GovernanceDao governance();

    // ── Explicit migrations ────────────────────────────────────────────────────────────────
    // Additive-only: operational data (reservations, audit, governance) is preserved across
    // upgrades. Destructive fallback has been removed so a missing migration fails fast
    // instead of silently wiping the on-device DB.

    static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `reservation_dedup_keys` (" +
                    "`key` TEXT NOT NULL, " +
                    "`reservationId` TEXT NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, " +
                    "`expiresAt` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`key`))");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_reservation_dedup_keys_expiresAt` " +
                    "ON `reservation_dedup_keys` (`expiresAt`)");
        }
    };

    static final Migration MIGRATION_2_3 = new Migration(2, 3) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `inventory_resources` (" +
                    "`id` TEXT NOT NULL, " +
                    "`assetId` TEXT NOT NULL, " +
                    "`schoolId` TEXT NOT NULL, " +
                    "`totalStock` INTEGER NOT NULL, " +
                    "`availableStock` INTEGER NOT NULL, " +
                    "`optimisticLockVersion` INTEGER NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, " +
                    "`updatedAt` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`id`))");
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_inventory_resources_assetId_schoolId` " +
                    "ON `inventory_resources` (`assetId`, `schoolId`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_inventory_resources_schoolId` " +
                    "ON `inventory_resources` (`schoolId`)");

            db.execSQL("CREATE TABLE IF NOT EXISTS `service_counters` (" +
                    "`id` TEXT NOT NULL, " +
                    "`code` TEXT NOT NULL, " +
                    "`schoolId` TEXT NOT NULL, " +
                    "`name` TEXT NOT NULL, " +
                    "`capacity` INTEGER NOT NULL, " +
                    "`currentOccupancy` INTEGER NOT NULL, " +
                    "`optimisticLockVersion` INTEGER NOT NULL, " +
                    "`status` TEXT NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, " +
                    "`updatedAt` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`id`))");
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_service_counters_code_schoolId` " +
                    "ON `service_counters` (`code`, `schoolId`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_service_counters_schoolId` " +
                    "ON `service_counters` (`schoolId`)");
        }
    };

    static final Migration MIGRATION_3_4 = new Migration(3, 4) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            // Settlement bookkeeping on reservations.
            db.execSQL("ALTER TABLE `reservations` ADD COLUMN `settledFlag` INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE `reservations` ADD COLUMN `settledAt` INTEGER NOT NULL DEFAULT 0");
        }
    };

    static final Migration MIGRATION_4_5 = new Migration(4, 5) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            // Organization ownership on ops tasks so RBAC boundary rules (school/department/class)
            // apply the same way they do everywhere else. Existing rows default to empty schoolId,
            // which is then invisible to every non-admin — safe-by-default for the legacy data.
            db.execSQL("ALTER TABLE `operation_tasks` ADD COLUMN `schoolId` TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE `operation_tasks` ADD COLUMN `departmentId` TEXT");
            db.execSQL("ALTER TABLE `operation_tasks` ADD COLUMN `classId` TEXT");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_operation_tasks_schoolId` ON `operation_tasks` (`schoolId`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_operation_tasks_departmentId` ON `operation_tasks` (`departmentId`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_operation_tasks_classId` ON `operation_tasks` (`classId`)");
        }
    };

    private static volatile AppDatabase INSTANCE;
    public static AppDatabase get(Context ctx) {
        if (INSTANCE == null) {
            synchronized (AppDatabase.class) {
                if (INSTANCE == null) {
                    INSTANCE = Room.databaseBuilder(ctx.getApplicationContext(),
                            AppDatabase.class, "campus.db")
                            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                            .build();
                }
            }
        }
        return INSTANCE;
    }

    /** For tests only. */
    public static void setForTest(AppDatabase db) { INSTANCE = db; }
}
