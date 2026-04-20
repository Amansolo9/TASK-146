package com.eaglepoint.campus.ui.main;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.eaglepoint.campus.R;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.security.Session;
import com.eaglepoint.campus.ui.login.LoginActivity;
import com.eaglepoint.campus.ui.masterdata.MasterDataActivity;
import com.eaglepoint.campus.ui.ops.OpsBoardActivity;
import com.eaglepoint.campus.ui.parking.ParkingActivity;
import com.eaglepoint.campus.ui.reports.ReportsActivity;
import com.eaglepoint.campus.ui.reservation.ReservationListActivity;

public class MainActivity extends AppCompatActivity {
    @Override protected void onCreate(Bundle s) {
        super.onCreate(s);
        if (!requireSession()) return;
        setContentView(R.layout.activity_main);
        UserEntity u = Session.current();
        ((TextView) findViewById(R.id.greeting)).setText("Welcome, " + u.username + " (" + u.role + ")");
        ((Button) findViewById(R.id.goReservations)).setOnClickListener(v -> startActivity(new Intent(this, ReservationListActivity.class)));
        ((Button) findViewById(R.id.goParking)).setOnClickListener(v -> startActivity(new Intent(this, ParkingActivity.class)));
        ((Button) findViewById(R.id.goAssets)).setOnClickListener(v -> startActivity(new Intent(this, MasterDataActivity.class)));
        ((Button) findViewById(R.id.goOps)).setOnClickListener(v -> startActivity(new Intent(this, OpsBoardActivity.class)));
        ((Button) findViewById(R.id.goReports)).setOnClickListener(v -> startActivity(new Intent(this, ReportsActivity.class)));
    }

    @Override protected void onResume() {
        super.onResume();
        requireSession();
    }

    /** Defense-in-depth: bounce to login if there is no active session. Returns true when ok. */
    private boolean requireSession() {
        if (Session.current() == null) {
            Intent i = new Intent(this, LoginActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            finish();
            return false;
        }
        return true;
    }
}
