package com.eaglepoint.campus.ui.reservation;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.eaglepoint.campus.R;
import com.eaglepoint.campus.data.entity.ReservationEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.security.Session;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Detail screen exposes valid next actions based on reservation state and acting role.
 * All mutations go through ReservationsViewModel -> UseCase layer.
 */
public class ReservationDetailActivity extends AppCompatActivity {
    private ReservationsViewModel vm;
    private String resId;

    @Override protected void onCreate(Bundle s) {
        super.onCreate(s);
        setContentView(R.layout.activity_reservation_detail);
        resId = getIntent().getStringExtra("id");
        vm = new ViewModelProvider(this).get(ReservationsViewModel.class);

        TextView header = findViewById(R.id.header);
        TextView body = findViewById(R.id.body);
        TextView status = findViewById(R.id.status);
        Button confirmBtn = findViewById(R.id.confirmBtn);
        Button cancelBtn = findViewById(R.id.cancelBtn);
        Button checkInBtn = findViewById(R.id.checkInBtn);
        Button checkOutBtn = findViewById(R.id.checkOutBtn);
        Button rescheduleBtn = findViewById(R.id.rescheduleBtn);

        vm.status().observe(this, status::setText);
        vm.detail().observe(this, r -> render(r, header, body, confirmBtn, cancelBtn, checkInBtn, checkOutBtn, rescheduleBtn));

        confirmBtn.setOnClickListener(v -> {
            ReservationEntity r = vm.detail().getValue();
            if (r == null) return;
            vm.confirm(r.confirmationToken, x -> vm.loadById(resId));
        });
        cancelBtn.setOnClickListener(v -> vm.cancel(resId, "user-cancel", x -> vm.loadById(resId)));
        checkInBtn.setOnClickListener(v -> vm.checkIn(resId, x -> vm.loadById(resId)));
        checkOutBtn.setOnClickListener(v -> vm.checkOut(resId, x -> vm.loadById(resId)));
        rescheduleBtn.setOnClickListener(v -> {
            ReservationEntity r = vm.detail().getValue();
            if (r == null) return;
            long shift = 60L * 60 * 1000;
            vm.reschedule(resId, r.startTime + shift, r.endTime + shift, x -> vm.loadById(resId));
        });
        vm.loadById(resId);
    }

    private void render(ReservationEntity r, TextView h, TextView b,
                        Button confirm, Button cancel, Button in, Button out, Button reschedule) {
        if (r == null) { h.setText("(not found)"); return; }
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
        h.setText(String.format(Locale.US, "%s • %s", r.reservationType, r.state));
        b.setText(String.format(Locale.US,
                "Resource: %s\nWindow: %s → %s\nRequester: %s\nSchool: %s\nBreach: %s",
                r.resourceId, fmt.format(new Date(r.startTime)), fmt.format(new Date(r.endTime)),
                r.requesterUserId, r.schoolId, r.breachFlag));
        UserEntity me = Session.current();
        boolean isAdmin = me != null && "ADMINISTRATOR".equals(me.role);
        boolean isOwner = me != null && me.id.equals(r.requesterUserId);
        boolean canMutate = isAdmin || isOwner;

        confirm.setVisibility(canMutate && "draft".equals(r.state) ? View.VISIBLE : View.GONE);
        cancel.setVisibility(canMutate && canCancel(r.state) ? View.VISIBLE : View.GONE);
        in.setVisibility(canMutate && ("confirmed".equals(r.state) || "rescheduled".equals(r.state)) ? View.VISIBLE : View.GONE);
        out.setVisibility(canMutate && "checked_in".equals(r.state) ? View.VISIBLE : View.GONE);
        reschedule.setVisibility(canMutate && ("confirmed".equals(r.state) || "rescheduled".equals(r.state)) ? View.VISIBLE : View.GONE);
    }

    private boolean canCancel(String state) {
        return "draft".equals(state) || "confirmed".equals(state) || "rescheduled".equals(state);
    }
}
