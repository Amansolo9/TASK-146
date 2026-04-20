package com.eaglepoint.campus;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.ParkingLotEntity;
import com.eaglepoint.campus.data.entity.ParkingSpaceEntity;
import com.eaglepoint.campus.data.entity.UserClassAssignmentEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.security.PasswordHasher;
import com.eaglepoint.campus.domain.usecase.CreateReservationUseCase;

import java.util.UUID;

/** Helpers shared across instrumentation tests. */
public final class TestFactory {
    private TestFactory() {}

    public static UserEntity student(AppDatabase db, String schoolId) {
        return user(db, "STUDENT", schoolId, null);
    }
    public static UserEntity teacher(AppDatabase db, String schoolId, String departmentId) {
        return user(db, "TEACHER", schoolId, departmentId);
    }
    public static UserEntity admin(AppDatabase db) {
        return user(db, "ADMINISTRATOR", null, null);
    }

    public static UserEntity user(AppDatabase db, String role, String schoolId, String departmentId) {
        UserEntity u = new UserEntity();
        u.id = UUID.randomUUID().toString();
        u.username = role.toLowerCase() + "-" + u.id.substring(0, 4);
        u.passwordHash = PasswordHasher.hash("pw12345678");
        u.role = role;
        u.status = "ACTIVE";
        u.schoolId = schoolId;
        u.departmentId = departmentId;
        u.createdAt = System.currentTimeMillis();
        db.users().insert(u);
        return u;
    }

    public static void assignClass(AppDatabase db, UserEntity u, String classId) {
        UserClassAssignmentEntity a = new UserClassAssignmentEntity();
        a.userId = u.id; a.classId = classId;
        db.users().assignClass(a);
    }

    public static void seedLotAndSpace(AppDatabase db, String schoolId, String lotId, String spaceId) {
        ParkingLotEntity lot = new ParkingLotEntity();
        lot.id = lotId; lot.schoolId = schoolId; lot.name = lotId.toUpperCase(); lot.capacity = 10;
        lot.openTimeMin = 0; lot.closeTimeMin = 24 * 60;
        db.parking().insertLot(lot);
        ParkingSpaceEntity sp = new ParkingSpaceEntity();
        sp.id = spaceId; sp.lotId = lotId; sp.spaceCode = "X"; sp.status = "available"; sp.optimisticLockVersion = 1;
        db.parking().insertSpace(sp);
    }

    public static CreateReservationUseCase.Input futureInput(String spaceId, String schoolId) {
        CreateReservationUseCase.Input in = new CreateReservationUseCase.Input();
        in.reservationType = "parking";
        in.resourceType = "parking_space";
        in.resourceId = spaceId;
        in.schoolId = schoolId;
        in.startTime = System.currentTimeMillis() + 3600_000;
        in.endTime = in.startTime + 3600_000;
        return in;
    }
}
