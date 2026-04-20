package com.eaglepoint.campus.domain.usecase;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.AuditLogEntity;
import com.eaglepoint.campus.data.entity.OperationTaskEntity;
import com.eaglepoint.campus.data.entity.OperationTaskHistoryEntity;
import com.eaglepoint.campus.data.entity.ReservationEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.ErrorCodes;
import com.eaglepoint.campus.domain.Result;
import com.eaglepoint.campus.domain.security.ScopePolicy;

import java.util.*;

/**
 * Ops board workflow. Fire/Rush transitions enqueue a local print ticket with a deterministic
 * idempotency key derived from task + action, so repeated taps do not duplicate print jobs.
 *
 * Authorization model:
 *  - Every task carries schoolId (required) and optional departmentId/classId.
 *  - Reads and mutations go through {@link ScopePolicy} so administrators see every school on
 *    the device while non-admin actors are bounded by their own school/department.
 */
public class OpsBoardUseCase {
    private static final Map<String, Set<String>> ALLOWED = new HashMap<>();
    static {
        ALLOWED.put("queued", new HashSet<>(Arrays.asList("hold","fire","rush","cancel")));
        ALLOWED.put("hold", new HashSet<>(Arrays.asList("queued","fire","rush","cancel")));
        ALLOWED.put("fire", new HashSet<>(Arrays.asList("rush","done","cancel")));
        ALLOWED.put("rush", new HashSet<>(Arrays.asList("done","cancel")));
    }
    private static final Set<String> PRINT_ACTIONS = new HashSet<>(Arrays.asList("fire","rush"));

    public interface PrintGateway {
        Result<?> enqueueTicket(String idemKey, String taskId, String payloadRef);
    }

    private final AppDatabase db;
    private final ScopePolicy scope;
    private final PrintGateway printGateway;

    public OpsBoardUseCase(AppDatabase db, ScopePolicy scope, PrintGateway printGateway) {
        this.db = db; this.scope = scope; this.printGateway = printGateway;
    }
    public OpsBoardUseCase(AppDatabase db, ScopePolicy scope) { this(db, scope, null); }
    /** Back-compat: builds its own ScopePolicy from the db's UserDao. */
    public OpsBoardUseCase(AppDatabase db, PrintGateway printGateway) {
        this(db, new ScopePolicy(db.users()), printGateway);
    }
    public OpsBoardUseCase(AppDatabase db) { this(db, new ScopePolicy(db.users()), null); }

    public Result<OperationTaskEntity> create(UserEntity actor, String category, int priority, int seq,
                                              String linkedReservationId, String title,
                                              String schoolId, String departmentId, String classId) {
        if (actor == null) return Result.err(ErrorCodes.AUTH_INVALID, "login required");
        // Inherit scope from the linked reservation when present — keeps ops tasks in the
        // same org context as the reservation they were spawned from.
        if (linkedReservationId != null) {
            ReservationEntity r = db.reservations().findById(linkedReservationId);
            if (r != null) {
                if (schoolId == null) schoolId = r.schoolId;
                if (departmentId == null) departmentId = r.departmentId;
                if (classId == null) classId = r.classId;
            }
        }
        if (schoolId == null || schoolId.isEmpty())
            return Result.err(ErrorCodes.VALIDATION, "schoolId required for operation task");
        Result<Void> scoped = scope.assertReservationCreate(actor, schoolId, departmentId, classId);
        if (!scoped.ok) return Result.err(scoped.error.code, scoped.error.message);

        OperationTaskEntity t = new OperationTaskEntity();
        t.id = UUID.randomUUID().toString();
        t.category = category == null ? "general" : category;
        t.priority = priority;
        t.sequenceNo = seq;
        t.linkedReservationId = linkedReservationId;
        t.title = title;
        t.state = "queued";
        t.createdAt = System.currentTimeMillis();
        t.updatedAt = t.createdAt;
        t.schoolId = schoolId;
        t.departmentId = departmentId;
        t.classId = classId;
        db.ops().insert(t);
        return Result.ok(t, t.id);
    }

    /** Backwards-compatible overload that derives scope from the linked reservation or the actor. */
    public Result<OperationTaskEntity> create(UserEntity actor, String category, int priority, int seq,
                                              String linkedReservationId, String title) {
        String school = null, department = null, classId = null;
        if (actor != null) { school = actor.schoolId; department = actor.departmentId; }
        return create(actor, category, priority, seq, linkedReservationId, title, school, department, classId);
    }

    public Result<OperationTaskEntity> transition(UserEntity actor, String taskId, String action) {
        if (actor == null) return Result.err(ErrorCodes.AUTH_INVALID, "login required");
        OperationTaskEntity t = db.ops().findById(taskId);
        if (t == null) return Result.err(ErrorCodes.VALIDATION, "not found");

        // Authoritative scope check — even if the caller obtained the id out-of-band, admins may
        // cross schools and non-admins must match school/department/class ownership.
        Result<Void> vis = assertTaskScope(actor, t);
        if (!vis.ok) return Result.err(vis.error.code, vis.error.message);

        Set<String> ok = ALLOWED.get(t.state);
        if (ok == null || !ok.contains(action))
            return Result.err(ErrorCodes.INVALID_STATE, t.state + " -> " + action);
        long now = System.currentTimeMillis();
        final Result<OperationTaskEntity>[] out = new Result[1];
        db.runInTransaction(() -> {
            int rows = db.ops().casState(t.id, t.state, action, now);
            if (rows != 1) { out[0] = Result.err(ErrorCodes.OPTIMISTIC_LOCK, "conflict"); return; }
            OperationTaskHistoryEntity h = new OperationTaskHistoryEntity();
            h.id = UUID.randomUUID().toString();
            h.taskId = t.id; h.oldState = t.state; h.newState = action;
            h.actorUserId = actor.id; h.createdAt = now;
            db.ops().insertHistory(h);

            AuditLogEntity a = new AuditLogEntity();
            a.id = UUID.randomUUID().toString();
            a.entityType = "operation_task"; a.entityId = t.id;
            a.actorUserId = actor.id; a.actionType = action;
            a.beforeSummary = t.state; a.afterSummary = action;
            a.createdAt = now;
            db.governance().insertAudit(a);
            out[0] = Result.ok(db.ops().findById(t.id), t.id);
        });
        Result<OperationTaskEntity> r = out[0];
        if (r != null && r.ok && printGateway != null && PRINT_ACTIONS.contains(action)) {
            String idem = "task:" + t.id + ":" + action;
            String payload = "ticket:" + t.id + ":" + action + ":" + (t.title == null ? "" : t.title);
            Result<?> p = printGateway.enqueueTicket(idem, t.id, payload);
            AuditLogEntity a = new AuditLogEntity();
            a.id = UUID.randomUUID().toString();
            a.entityType = "operation_task"; a.entityId = t.id;
            a.actorUserId = actor.id; a.actionType = "enqueue_print_" + action;
            a.afterSummary = p.ok ? "queued" : (p.error.code + ":" + p.error.message);
            a.createdAt = System.currentTimeMillis();
            db.governance().insertAudit(a);
        }
        return r;
    }

    /**
     * Actor-aware board read. Admin sees all; non-admin is filtered by school *and* by
     * department/class using the same policy as mutation checks so visibility cannot drift
     * out of sync with authorization.
     */
    public List<OperationTaskEntity> board(UserEntity actor) {
        if (actor == null) return Collections.emptyList();
        if (scope.isAdmin(actor)) return db.ops().boardAll();
        if (actor.schoolId == null) return Collections.emptyList();
        List<OperationTaskEntity> schoolRows = db.ops().boardForSchool(actor.schoolId);
        List<OperationTaskEntity> visible = new ArrayList<>(schoolRows.size());
        for (OperationTaskEntity t : schoolRows) {
            if (assertTaskScope(actor, t).ok) visible.add(t);
        }
        return visible;
    }

    private Result<Void> assertTaskScope(UserEntity actor, OperationTaskEntity t) {
        Result<Void> s = scope.assertSchoolRead(actor, t.schoolId);
        if (!s.ok) return s;
        Result<Void> d = scope.assertDepartment(actor, t.departmentId);
        if (!d.ok) return d;
        return scope.assertClass(actor, t.classId);
    }
}
