package com.eaglepoint.campus.ui;

import com.eaglepoint.campus.CampusApp;
import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.domain.security.ScopePolicy;
import com.eaglepoint.campus.domain.usecase.AssetGovernanceUseCase;
import com.eaglepoint.campus.domain.usecase.CancelReservationUseCase;
import com.eaglepoint.campus.domain.usecase.CheckInOutUseCase;
import com.eaglepoint.campus.domain.usecase.ConfirmReservationUseCase;
import com.eaglepoint.campus.domain.usecase.CreateReservationUseCase;
import com.eaglepoint.campus.domain.usecase.KpiUseCase;
import com.eaglepoint.campus.domain.usecase.LoginUseCase;
import com.eaglepoint.campus.domain.usecase.OpsBoardUseCase;
import com.eaglepoint.campus.domain.usecase.RescheduleReservationUseCase;
import com.eaglepoint.campus.domain.usecase.ReservationQueryUseCase;

/**
 * Lightweight service locator for UI-facing wiring. Activities receive use-cases
 * from here and never touch DAOs directly for protected flows.
 */
public final class ServiceLocator {
    private ServiceLocator() {}

    public static AppDatabase db() { return CampusApp.get().db(); }
    public static ScopePolicy scope() { return new ScopePolicy(db().users()); }

    public static LoginUseCase login() { return new LoginUseCase(db().users()); }
    public static ReservationQueryUseCase reservationQuery() { return new ReservationQueryUseCase(db(), scope()); }
    public static com.eaglepoint.campus.domain.usecase.GetReservationDetailUseCase reservationDetail() {
        return new com.eaglepoint.campus.domain.usecase.GetReservationDetailUseCase(db(), scope());
    }
    public static CreateReservationUseCase createReservation() { return new CreateReservationUseCase(db(), scope()); }
    public static ConfirmReservationUseCase confirmReservation() { return new ConfirmReservationUseCase(db(), scope()); }
    public static CancelReservationUseCase cancelReservation() { return new CancelReservationUseCase(db(), scope()); }
    public static RescheduleReservationUseCase rescheduleReservation() { return new RescheduleReservationUseCase(db(), scope()); }
    public static CheckInOutUseCase checkInOut() { return new CheckInOutUseCase(db(), scope()); }
    public static com.eaglepoint.campus.print.PrintQueueService printQueue() {
        return new com.eaglepoint.campus.print.PrintQueueService(db(),
            new com.eaglepoint.campus.print.DefaultPrinterFactory(CampusApp.get(), db()));
    }
    public static OpsBoardUseCase opsBoard() {
        final com.eaglepoint.campus.print.PrintQueueService pq = printQueue();
        return new OpsBoardUseCase(db(), scope(), (idem, taskId, payloadRef) -> {
            // Pick first active printer or fall back to virtual.
            java.util.List<com.eaglepoint.campus.data.entity.PrinterDeviceEntity> printers = db().printing().printers();
            String printerId = null; String conn = "bluetooth";
            for (com.eaglepoint.campus.data.entity.PrinterDeviceEntity p : printers) {
                if (p.activeFlag) { printerId = p.id; conn = p.connectionType; break; }
            }
            return pq.enqueue(idem, printerId, conn, payloadRef, taskId, null);
        });
    }
    public static AssetGovernanceUseCase assetGovernance() { return new AssetGovernanceUseCase(db()); }
    /** Process-wide preview loader (shared bounded cache). */
    private static volatile com.eaglepoint.campus.preview.PreviewLoader PREVIEW;
    public static com.eaglepoint.campus.preview.PreviewLoader preview() {
        com.eaglepoint.campus.preview.PreviewLoader p = PREVIEW;
        if (p == null) {
            synchronized (ServiceLocator.class) {
                p = PREVIEW;
                if (p == null) p = PREVIEW = new com.eaglepoint.campus.preview.PreviewLoader();
            }
        }
        return p;
    }
    public static KpiUseCase kpi() { return new KpiUseCase(db()); }
}
