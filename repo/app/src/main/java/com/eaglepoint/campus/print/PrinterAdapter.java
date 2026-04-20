package com.eaglepoint.campus.print;

public interface PrinterAdapter {
    /** True if printer is currently reachable/paired locally. */
    boolean isAvailable();
    /** Returns true when payload was printed locally; throws/false otherwise. No remote fallback allowed. */
    boolean print(byte[] payload) throws Exception;
}
