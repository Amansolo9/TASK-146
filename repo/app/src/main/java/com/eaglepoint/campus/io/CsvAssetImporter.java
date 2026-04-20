package com.eaglepoint.campus.io;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.AssetEntity;
import com.eaglepoint.campus.data.entity.ImportBatchEntity;
import com.eaglepoint.campus.data.entity.ImportRowEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.Result;
import com.eaglepoint.campus.domain.usecase.AssetGovernanceUseCase;

import java.io.BufferedReader;
import java.io.Reader;
import java.util.*;

/** CSV import for assets with per-row validation and dedup. */
public class CsvAssetImporter {
    private final AppDatabase db;
    private final AssetGovernanceUseCase assets;

    public CsvAssetImporter(AppDatabase db, AssetGovernanceUseCase assets) { this.db = db; this.assets = assets; }

    public static class Report {
        public String batchId;
        public int total;
        public int accepted;
        public int rejected;
        public final List<String> errors = new ArrayList<>();
    }

    public Report importAssets(UserEntity actor, String filename, Reader source) throws java.io.IOException {
        Report rep = new Report();
        ImportBatchEntity batch = new ImportBatchEntity();
        batch.id = UUID.randomUUID().toString();
        batch.entityType = "asset";
        batch.filename = filename;
        batch.createdAt = System.currentTimeMillis();
        batch.createdBy = actor.id;
        batch.status = "validated";
        db.assets().insertBatch(batch);
        rep.batchId = batch.id;

        BufferedReader br = new BufferedReader(source);
        String header = br.readLine();
        List<String> cols = Csv.parseLine(header);
        int iTag = cols.indexOf("assetTag"), iSchool = cols.indexOf("schoolId"),
            iTitle = cols.indexOf("title"), iCat = cols.indexOf("category");
        if (iTag < 0 || iSchool < 0 || iTitle < 0 || iCat < 0) {
            batch.status = "failed"; db.assets().updateBatch(batch);
            rep.errors.add("missing required columns: assetTag,schoolId,title,category");
            return rep;
        }
        String line;
        int idx = 0;
        Set<String> seenKeys = new HashSet<>();
        List<ImportRowEntity> rowsBatch = new ArrayList<>();
        while ((line = br.readLine()) != null) {
            idx++;
            rep.total++;
            List<String> row = Csv.parseLine(line);
            ImportRowEntity ir = new ImportRowEntity();
            ir.id = UUID.randomUUID().toString();
            ir.batchId = batch.id;
            ir.rowIndex = idx;
            ir.rawPayload = line;
            List<String> errs = new ArrayList<>();
            if (row.size() <= Math.max(Math.max(iTag, iSchool), Math.max(iTitle, iCat))) errs.add("short row");
            String tag = get(row, iTag), school = get(row, iSchool), title = get(row, iTitle), cat = get(row, iCat);
            if (isEmpty(tag) || isEmpty(school) || isEmpty(title) || isEmpty(cat)) errs.add("missing required field");
            String key = tag + "|" + school;
            if (!isEmpty(tag) && !seenKeys.add(key)) errs.add("duplicate-in-batch");
            if (errs.isEmpty()) {
                AssetEntity a = new AssetEntity();
                a.assetTag = tag; a.schoolId = school; a.title = title; a.category = cat;
                a.lifecycleStatus = "draft";
                Result<AssetEntity> r = assets.upsert(actor, a);
                if (r.ok) { ir.acceptedFlag = true; rep.accepted++; }
                else { errs.add(r.error.code + ":" + r.error.message); rep.rejected++; }
            } else {
                rep.rejected++;
            }
            ir.validationErrors = String.join(";", errs);
            rowsBatch.add(ir);
        }
        db.assets().insertRows(rowsBatch);
        batch.status = rep.rejected > 0 ? "committed_with_errors" : "committed";
        db.assets().updateBatch(batch);
        return rep;
    }

    private static String get(List<String> r, int i) { return i >= 0 && i < r.size() ? r.get(i) : null; }
    private static boolean isEmpty(String s) { return s == null || s.trim().isEmpty(); }
}
