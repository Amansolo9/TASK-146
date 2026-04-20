package com.eaglepoint.campus.ui.reservation;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.eaglepoint.campus.CampusApp;
import com.eaglepoint.campus.data.entity.ReservationEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.Result;
import com.eaglepoint.campus.domain.security.Session;
import com.eaglepoint.campus.domain.usecase.CancelReservationUseCase;
import com.eaglepoint.campus.domain.usecase.CheckInOutUseCase;
import com.eaglepoint.campus.domain.usecase.ConfirmReservationUseCase;
import com.eaglepoint.campus.domain.usecase.CreateReservationUseCase;
import com.eaglepoint.campus.domain.usecase.RescheduleReservationUseCase;
import com.eaglepoint.campus.domain.usecase.ReservationQueryUseCase;
import com.eaglepoint.campus.ui.ServiceLocator;

import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class ReservationsViewModel extends ViewModel {
    private final MutableLiveData<List<ReservationEntity>> items = new MutableLiveData<>(Collections.emptyList());
    private final MutableLiveData<String> status = new MutableLiveData<>();
    private final MutableLiveData<ReservationEntity> detail = new MutableLiveData<>();

    public LiveData<List<ReservationEntity>> items() { return items; }
    public LiveData<String> status() { return status; }
    public LiveData<ReservationEntity> detail() { return detail; }

    public void refresh(ReservationQueryUseCase.Filter f) {
        CampusApp.get().io().execute(() -> {
            UserEntity actor = Session.current();
            List<ReservationEntity> rows = ServiceLocator.reservationQuery().list(actor, f);
            items.postValue(rows);
        });
    }

    public void loadById(String id) {
        CampusApp.get().io().execute(() -> {
            com.eaglepoint.campus.domain.Result<ReservationEntity> r =
                    ServiceLocator.reservationDetail().run(Session.current(), id);
            if (r.ok) {
                detail.postValue(r.data);
            } else {
                detail.postValue(null);
                status.postValue(r.error.code + ": " + r.error.message);
            }
        });
    }

    public void create(CreateReservationUseCase.Input in, OnDone cb) {
        CampusApp.get().io().execute(() -> {
            Result<ReservationEntity> r = ServiceLocator.createReservation().run(Session.current(), in);
            report(r); cb.done(r);
        });
    }

    public void confirm(String token, OnDone cb) {
        CampusApp.get().io().execute(() -> {
            Result<ReservationEntity> r = ServiceLocator.confirmReservation().run(Session.current(), token);
            report(r); cb.done(r);
        });
    }

    public void cancel(String id, String reason, OnDone cb) {
        CampusApp.get().io().execute(() -> {
            Result<ReservationEntity> r = ServiceLocator.cancelReservation().run(Session.current(), id, reason);
            report(r); cb.done(r);
        });
    }

    public void reschedule(String id, long start, long end, OnDone cb) {
        CampusApp.get().io().execute(() -> {
            Result<ReservationEntity> r = ServiceLocator.rescheduleReservation().run(Session.current(), id, start, end);
            report(r); cb.done(r);
        });
    }

    public void checkIn(String id, OnDone cb) {
        CampusApp.get().io().execute(() -> {
            Result<ReservationEntity> r = ServiceLocator.checkInOut().checkIn(Session.current(), id);
            report(r); cb.done(r);
        });
    }

    public void checkOut(String id, OnDone cb) {
        CampusApp.get().io().execute(() -> {
            Result<ReservationEntity> r = ServiceLocator.checkInOut().checkOut(Session.current(), id);
            report(r); cb.done(r);
        });
    }

    private void report(Result<?> r) {
        status.postValue(r.ok ? "OK" : String.format(Locale.US, "%s: %s", r.error.code, r.error.message));
    }

    public interface OnDone { void done(Result<ReservationEntity> r); }
}
