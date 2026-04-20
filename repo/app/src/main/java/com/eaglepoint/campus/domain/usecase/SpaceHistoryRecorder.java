package com.eaglepoint.campus.domain.usecase;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.SpaceStatusHistoryEntity;

import java.util.UUID;

/**
 * Centralized recorder for {@code space_status_history}. Every status transition — whether user
 * initiated (create, admin change, check-in, check-out, cancel) or system-driven (timeout, auto
 * release) — routes through here so the history table is always complete.
 * Pass {@code actorUserId = null} + {@code SYSTEM_ACTOR_MARK} to distinguish automated
 * transitions from user-driven ones in the audit trail.
 */
public final class SpaceHistoryRecorder {
    public static final String SYSTEM_ACTOR_MARK = "system";

    private SpaceHistoryRecorder() {}

    /** Record a transition. Caller is expected to be inside an open Room transaction. */
    public static void record(AppDatabase db, String spaceId, String oldStatus, String newStatus,
                              String actorUserId, String reason, long now) {
        if (spaceId == null || oldStatus == null || newStatus == null) return;
        SpaceStatusHistoryEntity h = new SpaceStatusHistoryEntity();
        h.id = UUID.randomUUID().toString();
        h.spaceId = spaceId;
        h.oldStatus = oldStatus;
        h.newStatus = newStatus;
        h.operatorUserId = actorUserId != null ? actorUserId : SYSTEM_ACTOR_MARK;
        h.createdAt = now;
        // SpaceStatusHistoryEntity doesn't carry a reason field today; surface it via operatorUserId
        // marker so automated transitions remain distinguishable. Extending the schema would also be
        // acceptable but is avoided here to minimize migration surface.
        db.parking().insertSpaceHistory(h);
    }
}
