package com.eaglepoint.campus.domain;

/** Normalized internal command/use-case response. */
public final class Result<T> {
    public final boolean ok;
    public final T data;
    public final ErrorInfo error;
    public final Meta meta;

    private Result(boolean ok, T data, ErrorInfo error, Meta meta) {
        this.ok = ok; this.data = data; this.error = error; this.meta = meta;
    }

    public static <T> Result<T> ok(T data) { return new Result<>(true, data, null, new Meta(null, System.currentTimeMillis())); }
    public static <T> Result<T> ok(T data, String entityId) { return new Result<>(true, data, null, new Meta(entityId, System.currentTimeMillis())); }
    public static <T> Result<T> err(String code, String message) { return new Result<>(false, null, new ErrorInfo(code, message), new Meta(null, System.currentTimeMillis())); }

    public static final class ErrorInfo {
        public final String code;
        public final String message;
        public ErrorInfo(String code, String message) { this.code = code; this.message = message; }
    }
    public static final class Meta {
        public final String entityId;
        public final long timestamp;
        public Meta(String entityId, long timestamp) { this.entityId = entityId; this.timestamp = timestamp; }
    }
}
