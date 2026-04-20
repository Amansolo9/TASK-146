package com.eaglepoint.campus.domain.usecase;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.AuditLogEntity;
import com.eaglepoint.campus.data.entity.ReservationEntity;
import com.eaglepoint.campus.data.entity.ReportRunEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.ErrorCodes;
import com.eaglepoint.campus.domain.Result;
import com.eaglepoint.campus.domain.security.ScopePolicy;
import com.eaglepoint.campus.io.Csv;
import com.eaglepoint.campus.search.FuzzySearch;
import com.eaglepoint.campus.data.entity.AssetEntity;

import java.io.Writer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Multi-dimensional reservation report. Filters: school, role, status, date range.
 * Admin may set schoolId; non-admin always bound to their own school.
 */
public class ReportUseCase {
    public static class Query {
        public String schoolId;    // optional admin narrow
        public String role;        // Student|Teacher|Counselor|Administrator|null
        public String state;
        public Long from;
        public Long to;
        public String titleLike;   // optional fuzzy hint on resource id / asset title
        public boolean fuzzy;      // enable Levenshtein matching on titleLike
        public int limit = 1000;
    }

    public static class Row {
        public final ReservationEntity r;
        public final String requesterRole;
        public Row(ReservationEntity r, String role) { this.r = r; this.requesterRole = role; }
    }

    private final AppDatabase db;
    private final ScopePolicy scope;
    public ReportUseCase(AppDatabase db, ScopePolicy scope) { this.db = db; this.scope = scope; }

    public Result<List<Row>> run(UserEntity actor, Query q) {
        if (actor == null) return Result.err(ErrorCodes.AUTH_INVALID, "login required");
        if (q == null) q = new Query();
        String schoolFilter = scope.schoolReadFilter(actor, q.schoolId);
        long from = q.from == null ? 0L : q.from;
        long to = q.to == null ? Long.MAX_VALUE : q.to;
        int limit = q.limit <= 0 ? 1000 : q.limit;

        List<ReservationEntity> raw = db.reservations().pageByFilter(schoolFilter, q.state, null, from, to, limit, 0);
        List<Row> out = new ArrayList<>();
        for (ReservationEntity r : raw) {
            UserEntity u = db.users().findById(r.requesterUserId);
            String role = u == null ? "" : u.role;
            if (q.role != null && !q.role.isEmpty() && !q.role.equalsIgnoreCase(role)) continue;
            if (q.titleLike != null && !q.titleLike.isEmpty()) {
                String needle = q.titleLike.toLowerCase(java.util.Locale.US);
                String assetTitle = "";
                if (r.resourceId != null) {
                    AssetEntity ae = db.assets().findById(r.resourceId);
                    if (ae != null && ae.title != null) assetTitle = ae.title;
                }
                String hay = (r.resourceId + " " + r.reservationType + " " + assetTitle)
                        .toLowerCase(java.util.Locale.US);
                if (q.fuzzy) {
                    int threshold = Math.max(2, needle.length() / 3);
                    int d = FuzzySearch.bestSubstringDistance(hay, needle);
                    if (d > threshold) continue;
                } else {
                    if (!hay.contains(needle)) continue;
                }
            }
            out.add(new Row(r, role));
        }

        ReportRunEntity rr = new ReportRunEntity();
        rr.id = UUID.randomUUID().toString();
        rr.reportType = "reservation_filtered";
        rr.createdBy = actor.id;
        rr.createdAt = System.currentTimeMillis();
        rr.status = "complete";
        rr.filtersBlob = summarizeFilters(q);
        db.governance().insertReportRun(rr);

        AuditLogEntity a = new AuditLogEntity();
        a.id = UUID.randomUUID().toString();
        a.entityType = "report_run"; a.entityId = rr.id;
        a.actorUserId = actor.id; a.actionType = "run";
        a.afterSummary = rr.filtersBlob;
        a.createdAt = rr.createdAt;
        db.governance().insertAudit(a);

        return Result.ok(out, rr.id);
    }

    public int writeCsv(List<Row> rows, Writer out) throws java.io.IOException {
        out.write(Csv.writeLine(Arrays.asList("id","type","state","role","requester","school","start","end","resource")));
        out.write("\n");
        if (rows == null) return 0;
        for (Row row : rows) {
            ReservationEntity r = row.r;
            out.write(Csv.writeLine(Arrays.asList(
                    r.id, r.reservationType, r.state, row.requesterRole, r.requesterUserId, r.schoolId,
                    String.valueOf(r.startTime), String.valueOf(r.endTime), r.resourceId == null ? "" : r.resourceId)));
            out.write("\n");
        }
        out.flush();
        return rows.size();
    }

    private String summarizeFilters(Query q) {
        return "school=" + q.schoolId + ",role=" + q.role + ",state=" + q.state
                + ",from=" + q.from + ",to=" + q.to + ",titleLike=" + q.titleLike + ",fuzzy=" + q.fuzzy;
    }
}
