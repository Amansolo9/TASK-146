package com.eaglepoint.campus.domain.usecase;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.ReservationEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.security.ScopePolicy;

import java.util.Collections;
import java.util.List;

/** Read-side use case. Applies ScopePolicy so admins see all schools, others see their own. */
public class ReservationQueryUseCase {
    public static class Filter {
        public String schoolId;     // preferred school when admin narrows; ignored for non-admin (forced)
        public String state;        // null = all
        public Long from;           // epoch ms lower bound
        public Long to;             // epoch ms upper bound
        public boolean onlyMine;    // non-admin: this is always implied false => they still see their own
        public int limit = 200;
        public int offset = 0;
    }

    private final AppDatabase db;
    private final ScopePolicy scope;
    public ReservationQueryUseCase(AppDatabase db, ScopePolicy scope) { this.db = db; this.scope = scope; }

    public List<ReservationEntity> list(UserEntity actor, Filter f) {
        if (actor == null) return Collections.emptyList();
        String schoolFilter = scope.schoolReadFilter(actor, f == null ? null : f.schoolId);
        long from = f == null || f.from == null ? 0L : f.from;
        long to = f == null || f.to == null ? Long.MAX_VALUE : f.to;
        String state = f == null ? null : f.state;
        String requesterId = (f != null && f.onlyMine) ? actor.id : null;
        int limit = f == null || f.limit <= 0 ? 200 : f.limit;
        int offset = f == null || f.offset < 0 ? 0 : f.offset;

        // Option-B breach semantics: "breach" is not a lifecycle state but a first-class flag on
        // rows that typically remain in state='canceled'. Route the filter to the breach-aware
        // DAO path so the UI chip matches the underlying model.
        if ("breach".equalsIgnoreCase(state)) {
            List<ReservationEntity> rows = db.reservations().pageBreach(schoolFilter, 1, limit, offset);
            if (requesterId != null) {
                java.util.List<ReservationEntity> mine = new java.util.ArrayList<>();
                for (ReservationEntity r : rows) if (requesterId.equals(r.requesterUserId)) mine.add(r);
                rows = mine;
            }
            if (from > 0L || to < Long.MAX_VALUE) {
                java.util.List<ReservationEntity> windowed = new java.util.ArrayList<>();
                for (ReservationEntity r : rows) if (r.startTime >= from && r.startTime <= to) windowed.add(r);
                rows = windowed;
            }
            return rows;
        }
        return db.reservations().pageByFilter(schoolFilter, state, requesterId, from, to, limit, offset);
    }
}
