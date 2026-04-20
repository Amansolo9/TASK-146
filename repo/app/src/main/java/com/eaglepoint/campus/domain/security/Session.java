package com.eaglepoint.campus.domain.security;

import com.eaglepoint.campus.data.entity.UserEntity;

/** Process-scoped current session. Cleared on logout. */
public final class Session {
    private static volatile UserEntity current;
    private static volatile long reauthAt;

    public static synchronized void set(UserEntity u) { current = u; reauthAt = 0L; }
    public static synchronized void clear() { current = null; reauthAt = 0L; }
    public static UserEntity current() { return current; }

    public static boolean isAdmin() { return current != null && "ADMINISTRATOR".equals(current.role); }
    public static void markReauth() { reauthAt = System.currentTimeMillis(); }
    /** Re-auth is considered fresh for 5 minutes. */
    public static boolean hasFreshReauth() {
        return reauthAt > 0 && (System.currentTimeMillis() - reauthAt) < 5 * 60_000L;
    }

    private Session() {}
}
