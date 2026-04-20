package com.eaglepoint.campus.ui.reports;

import android.app.AlertDialog;
import android.content.ContentValues;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.eaglepoint.campus.CampusApp;
import com.eaglepoint.campus.R;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.Result;
import com.eaglepoint.campus.domain.security.ScopePolicy;
import com.eaglepoint.campus.domain.security.Session;
import com.eaglepoint.campus.domain.usecase.KpiUseCase;
import com.eaglepoint.campus.domain.usecase.LoginUseCase;
import com.eaglepoint.campus.domain.usecase.ReportUseCase;
import com.eaglepoint.campus.domain.usecase.SensitiveExportUseCase;
import com.eaglepoint.campus.io.CsvAssetExporter;
import com.eaglepoint.campus.ui.common.TextAdapter;

import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class ReportsActivity extends AppCompatActivity {
    private final List<ReportUseCase.Row> lastRows = Collections.synchronizedList(new java.util.ArrayList<>());

    @Override protected void onCreate(Bundle s) {
        super.onCreate(s);
        setContentView(R.layout.activity_reports);

        TextView kpi = findViewById(R.id.kpi);
        TextView status = findViewById(R.id.status);

        Spinner roleSpinner = findViewById(R.id.filterRole);
        roleSpinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
                Arrays.asList("(any)","STUDENT","TEACHER","COUNSELOR","ADMINISTRATOR")));
        Spinner stateSpinner = findViewById(R.id.filterState);
        stateSpinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
                Arrays.asList("(any)","draft","confirmed","rescheduled","checked_in","checked_out","canceled","timed_out","breach")));

        EditText schoolBox = findViewById(R.id.filterSchool);
        EditText daysBox = findViewById(R.id.filterDays);
        EditText searchBox = findViewById(R.id.filterSearch);

        RecyclerView rv = findViewById(R.id.list);
        rv.setLayoutManager(new LinearLayoutManager(this));
        TextAdapter adapter = new TextAdapter();
        rv.setAdapter(adapter);

        Button runBtn = findViewById(R.id.runBtn);
        Button exportBtn = findViewById(R.id.exportBtn);
        Button exportEncBtn = findViewById(R.id.exportEncBtn);

        UserEntity me = Session.current();
        if (me == null) { finish(); return; }

        loadKpi(kpi);

        runBtn.setOnClickListener(v -> {
            CampusApp.get().io().execute(() -> {
                ReportUseCase.Query q = buildQuery(me, schoolBox, daysBox, searchBox, roleSpinner, stateSpinner);
                ReportUseCase uc = new ReportUseCase(CampusApp.get().db(), new ScopePolicy(CampusApp.get().db().users()));
                Result<List<ReportUseCase.Row>> r = uc.run(me, q);
                if (!r.ok) { runOnUiThread(() -> status.setText(r.error.code + ": " + r.error.message)); return; }
                lastRows.clear(); lastRows.addAll(r.data);
                java.util.List<String> lines = new java.util.ArrayList<>();
                for (ReportUseCase.Row row : r.data)
                    lines.add(row.r.reservationType + " • " + row.r.state + " • " + row.requesterRole + " • " + row.r.schoolId);
                runOnUiThread(() -> {
                    adapter.submitList(lines);
                    status.setText("Rows: " + r.data.size());
                });
            });
        });

        exportBtn.setOnClickListener(v -> CampusApp.get().io().execute(() -> {
            try {
                String fname = "report_" + System.currentTimeMillis() + ".csv";
                Uri uri = writeToDownloads(fname, "text/csv");
                try (OutputStream os = getContentResolver().openOutputStream(uri);
                     OutputStreamWriter w = new OutputStreamWriter(os, java.nio.charset.StandardCharsets.UTF_8)) {
                    new ReportUseCase(CampusApp.get().db(), new ScopePolicy(CampusApp.get().db().users()))
                            .writeCsv(new java.util.ArrayList<>(lastRows), w);
                }
                runOnUiThread(() -> status.setText("Exported: " + uri));
            } catch (Exception e) {
                runOnUiThread(() -> status.setText("Export failed: " + e.getMessage()));
            }
        }));

        exportEncBtn.setOnClickListener(v -> promptAdminExport(status));
    }

    private ReportUseCase.Query buildQuery(UserEntity me, EditText schoolBox, EditText daysBox,
                                           EditText searchBox, Spinner role, Spinner state) {
        ReportUseCase.Query q = new ReportUseCase.Query();
        String sid = schoolBox.getText().toString().trim();
        q.schoolId = sid.isEmpty() ? null : sid;
        int rolePos = role.getSelectedItemPosition();
        q.role = rolePos <= 0 ? null : (String) role.getSelectedItem();
        int statePos = state.getSelectedItemPosition();
        q.state = statePos <= 0 ? null : (String) state.getSelectedItem();
        int days; try { days = Integer.parseInt(daysBox.getText().toString().trim()); } catch (Exception e) { days = 30; }
        long now = System.currentTimeMillis();
        q.from = now - days * 24L * 60 * 60 * 1000;
        q.to = now + 365L * 24 * 60 * 60 * 1000;
        String s = searchBox.getText().toString().trim();
        q.titleLike = s.isEmpty() ? null : s;
        return q;
    }

    private void loadKpi(TextView target) {
        CampusApp.get().io().execute(() -> {
            UserEntity me = Session.current();
            String school = me != null && !"ADMINISTRATOR".equals(me.role) ? me.schoolId : null;
            KpiUseCase.Kpi k = new KpiUseCase(CampusApp.get().db())
                    .compute(school, 0L, Long.MAX_VALUE, 100);
            String text = String.format(Locale.US,
                    "draft→confirmed: %.2f · avgReviewMs: %d · quota: %.2f · confirmed=%d · draft=%d",
                    k.draftToConfirmedRate, (long) k.avgReviewCycleMs, k.quotaUtilization, k.confirmedCount, k.draftCount);
            runOnUiThread(() -> target.setText(text));
        });
    }

    private void promptAdminExport(TextView status) {
        final EditText passwd = new EditText(this);
        passwd.setHint("Admin password");
        passwd.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        new AlertDialog.Builder(this)
                .setTitle("Administrator re-auth")
                .setView(passwd)
                .setPositiveButton("Continue", (d, w) -> askExportPassphrase(status, passwd.getText().toString()))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void askExportPassphrase(TextView status, String adminPw) {
        final EditText box = new EditText(this);
        box.setHint("Export passphrase (≥8)");
        box.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        new AlertDialog.Builder(this)
                .setTitle("Export passphrase")
                .setView(box)
                .setPositiveButton("Export", (d, w) -> runEncryptedExport(status, adminPw, box.getText().toString()))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void runEncryptedExport(TextView status, String adminPw, String passphrase) {
        CampusApp.get().io().execute(() -> {
            LoginUseCase login = new LoginUseCase(CampusApp.get().db().users());
            Result<Boolean> re = login.reauthenticateAdmin(adminPw);
            if (!re.ok) { runOnUiThread(() -> status.setText(re.error.code + ": " + re.error.message)); return; }
            UserEntity me = Session.current();
            SensitiveExportUseCase uc = new SensitiveExportUseCase(CampusApp.get().db(),
                    new CsvAssetExporter(CampusApp.get().db()));
            List<String> fields = Arrays.asList("id","assetTag","schoolId","title","category","lifecycleStatus","versionNo");
            String school = me.schoolId != null ? me.schoolId : "school-a";
            Result<?> r = uc.exportAssetsEncrypted(me, getContentResolver(), school, fields, true, passphrase.toCharArray());
            runOnUiThread(() -> status.setText(r.ok ? "Encrypted export complete" : (r.error.code + ": " + r.error.message)));
        });
    }

    private Uri writeToDownloads(String filename, String mime) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentValues v = new ContentValues();
            v.put(MediaStore.Downloads.DISPLAY_NAME, filename);
            v.put(MediaStore.Downloads.MIME_TYPE, mime);
            v.put(MediaStore.Downloads.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS + "/Campus");
            Uri u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (u == null) throw new IllegalStateException("cannot create download entry");
            return u;
        }
        throw new IllegalStateException("Android 10+ required");
    }
}
