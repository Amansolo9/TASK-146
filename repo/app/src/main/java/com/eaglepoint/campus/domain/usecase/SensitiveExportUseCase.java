package com.eaglepoint.campus.domain.usecase;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.AuditLogEntity;
import com.eaglepoint.campus.data.entity.ExportJobEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.ErrorCodes;
import com.eaglepoint.campus.domain.Result;
import com.eaglepoint.campus.domain.security.AesExporter;
import com.eaglepoint.campus.domain.security.Session;
import com.eaglepoint.campus.io.CsvAssetExporter;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.util.List;
import java.util.UUID;

/** Administrator-only sensitive export. Requires fresh re-auth. Uses scoped storage Downloads. */
public class SensitiveExportUseCase {
    private final AppDatabase db;
    private final CsvAssetExporter assets;

    public SensitiveExportUseCase(AppDatabase db, CsvAssetExporter assets) { this.db = db; this.assets = assets; }

    public Result<ExportJobEntity> exportAssetsEncrypted(UserEntity actor, ContentResolver resolver,
                                                         String schoolId, List<String> fields, boolean mask,
                                                         char[] passphrase) {
        if (actor == null || !"ADMINISTRATOR".equals(actor.role))
            return Result.err(ErrorCodes.ADMIN_ONLY, "administrator required");
        if (!Session.hasFreshReauth())
            return Result.err(ErrorCodes.REAUTH_REQUIRED, "admin re-authentication required");
        if (passphrase == null || passphrase.length < 8)
            return Result.err(ErrorCodes.VALIDATION, "passphrase must be >=8 chars");

        ExportJobEntity job = new ExportJobEntity();
        job.id = UUID.randomUUID().toString();
        job.exportType = "assets_csv_encrypted";
        job.maskedFlag = mask; job.encryptedFlag = true;
        job.reauthUserId = actor.id; job.createdAt = System.currentTimeMillis(); job.status = "running";
        db.governance().insertExportJob(job);

        try {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            try (OutputStreamWriter w = new OutputStreamWriter(buf, java.nio.charset.StandardCharsets.UTF_8)) {
                assets.export(schoolId, new java.util.ArrayList<>(fields), mask, w);
            }
            String fname = "assets_" + System.currentTimeMillis() + ".csv.enc";
            Uri uri = writeToDownloads(resolver, fname);
            try (OutputStream out = resolver.openOutputStream(uri)) {
                if (out == null) throw new IllegalStateException("cannot open export stream");
                AesExporter.encryptTo(buf.toByteArray(), passphrase, out);
            }
            job.status = "complete"; job.outputPath = uri.toString();
            db.governance().updateExportJob(job);

            AuditLogEntity a = new AuditLogEntity();
            a.id = UUID.randomUUID().toString();
            a.entityType = "export_job"; a.entityId = job.id;
            a.actorUserId = actor.id; a.actionType = "export_sensitive";
            a.afterSummary = job.outputPath; a.createdAt = System.currentTimeMillis();
            db.governance().insertAudit(a);

            return Result.ok(job, job.id);
        } catch (Exception e) {
            job.status = "failed"; db.governance().updateExportJob(job);
            return Result.err("EXPORT_FAILED", e.getMessage());
        } finally {
            java.util.Arrays.fill(passphrase, '\0');
        }
    }

    private Uri writeToDownloads(ContentResolver cr, String filename) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentValues v = new ContentValues();
            v.put(MediaStore.Downloads.DISPLAY_NAME, filename);
            v.put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream");
            v.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Campus");
            Uri u = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (u == null) throw new IllegalStateException("cannot create download entry");
            return u;
        }
        throw new IllegalStateException("Android 10+ required");
    }
}
