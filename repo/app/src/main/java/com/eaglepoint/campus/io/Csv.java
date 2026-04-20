package com.eaglepoint.campus.io;

import java.util.ArrayList;
import java.util.List;

/** Minimal RFC4180-lean CSV parser/writer. */
public final class Csv {
    public static List<String> parseLine(String line) {
        List<String> out = new ArrayList<>();
        if (line == null) return out;
        StringBuilder cur = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < line.length() && line.charAt(i+1) == '"') { cur.append('"'); i++; }
                    else inQuotes = false;
                } else cur.append(c);
            } else {
                if (c == ',') { out.add(cur.toString()); cur.setLength(0); }
                else if (c == '"' && cur.length() == 0) inQuotes = true;
                else cur.append(c);
            }
        }
        out.add(cur.toString());
        return out;
    }

    public static String writeLine(List<String> cells) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) sb.append(',');
            String c = cells.get(i) == null ? "" : cells.get(i);
            boolean quote = c.contains(",") || c.contains("\"") || c.contains("\n");
            if (quote) sb.append('"').append(c.replace("\"", "\"\"")).append('"');
            else sb.append(c);
        }
        return sb.toString();
    }

    private Csv() {}
}
