package com.eaglepoint.campus.domain.usecase;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.ParkingLotEntity;
import com.eaglepoint.campus.data.entity.ParkingSpaceEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.security.ScopePolicy;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ParkingQueryUseCase {
    private final AppDatabase db;
    private final ScopePolicy scope;

    public ParkingQueryUseCase(AppDatabase db, ScopePolicy scope) { this.db = db; this.scope = scope; }

    public static class LotSpaces {
        public final ParkingLotEntity lot;
        public final List<ParkingSpaceEntity> spaces;
        public LotSpaces(ParkingLotEntity l, List<ParkingSpaceEntity> s) { lot = l; spaces = s; }
    }

    public List<LotSpaces> list(UserEntity actor) {
        if (actor == null) return Collections.emptyList();
        List<ParkingLotEntity> lots;
        if (scope.isAdmin(actor)) {
            lots = db.parking().lotsAll();
        } else {
            lots = actor.schoolId == null ? Collections.emptyList() : db.parking().lotsBySchool(actor.schoolId);
        }
        List<LotSpaces> out = new ArrayList<>();
        if (lots == null) return out;
        for (ParkingLotEntity lot : lots) out.add(new LotSpaces(lot, db.parking().spacesByLot(lot.id)));
        return out;
    }
}
