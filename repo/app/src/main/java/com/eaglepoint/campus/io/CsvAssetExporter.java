package com.eaglepoint.campus.io;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.AssetEntity;

import java.io.Writer;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** CSV export with per-field selection and optional masking. */
public class CsvAssetExporter {
    public static final Set<String> ALL_FIELDS = new HashSet<>(Arrays.asList(
            "id","assetTag","schoolId","title","category","lifecycleStatus","versionNo","updatedAt"));

    private final AppDatabase db;
    public CsvAssetExporter(AppDatabase db) { this.db = db; }

    /** Writes header + rows. Fields outside ALL_FIELDS are ignored. If mask=true, IDs/asset tags are last-4 masked. */
    public int export(String schoolId, List<String> fields, boolean mask, Writer out) throws java.io.IOException {
        fields.removeIf(f -> !ALL_FIELDS.contains(f));
        out.write(Csv.writeLine(fields));
        out.write("\n");
        int rows = 0, offset = 0, page = 1000;
        while (true) {
            List<AssetEntity> chunk = db.assets().page(schoolId, page, offset);
            if (chunk.isEmpty()) break;
            for (AssetEntity a : chunk) {
                java.util.List<String> cells = new java.util.ArrayList<>();
                for (String f : fields) cells.add(field(a, f, mask));
                out.write(Csv.writeLine(cells));
                out.write("\n");
                rows++;
            }
            offset += chunk.size();
        }
        out.flush();
        return rows;
    }

    private String field(AssetEntity a, String f, boolean mask) {
        switch (f) {
            case "id": return mask ? maskLast4(a.id) : a.id;
            case "assetTag": return mask ? maskLast4(a.assetTag) : a.assetTag;
            case "schoolId": return a.schoolId;
            case "title": return a.title;
            case "category": return a.category;
            case "lifecycleStatus": return a.lifecycleStatus;
            case "versionNo": return String.valueOf(a.versionNo);
            case "updatedAt": return String.valueOf(a.updatedAt);
            default: return "";
        }
    }

    public static String maskLast4(String s) {
        if (s == null) return "";
        if (s.length() <= 4) return "****";
        return String.format(Locale.US, "****%s", s.substring(s.length() - 4));
    }
}
