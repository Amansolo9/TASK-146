package com.eaglepoint.campus.domain.usecase;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.ReservationEntity;
import com.eaglepoint.campus.data.entity.ReservationHistoryEntity;

import java.util.List;

public class KpiUseCase {
    private final AppDatabase db;
    public KpiUseCase(AppDatabase db) { this.db = db; }

    public static class Kpi {
        public double draftToConfirmedRate;
        public double avgReviewCycleMs;
        public double quotaUtilization;
        public int confirmedCount;
        public int draftCount;
    }

    /**
     * Review cycle time = avg ms between first draft history entry and first confirmed entry
     * for reservations whose startTime is in [from,to]. Documented in ASSUMPTIONS.md.
     */
    public Kpi compute(String school, long from, long to, int capacityTarget) {
        Kpi k = new Kpi();
        k.draftCount = db.reservations().countDraft(school, from, to);
        k.confirmedCount = db.reservations().countConfirmed(school, from, to);
        int denom = k.draftCount + k.confirmedCount;
        k.draftToConfirmedRate = denom == 0 ? 0 : (double) k.confirmedCount / denom;

        // Average review cycle: sample up to 500 confirmed reservations in window.
        List<ReservationEntity> sample = db.reservations().pageByFilter(school, "confirmed", null, from, to, 500, 0);
        long total = 0; int n = 0;
        for (ReservationEntity r : sample) {
            List<ReservationHistoryEntity> hs = db.reservations().history(r.id);
            Long draftAt = null, confirmedAt = null;
            for (ReservationHistoryEntity h : hs) {
                if ("draft".equals(h.newState) && draftAt == null) draftAt = h.createdAt;
                if ("confirmed".equals(h.newState) && confirmedAt == null) confirmedAt = h.createdAt;
            }
            if (draftAt != null && confirmedAt != null && confirmedAt >= draftAt) {
                total += (confirmedAt - draftAt); n++;
            }
        }
        k.avgReviewCycleMs = n == 0 ? 0 : (double) total / n;
        k.quotaUtilization = capacityTarget <= 0 ? 0 : Math.min(1.0, (double) k.confirmedCount / capacityTarget);
        return k;
    }
}
