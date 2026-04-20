package com.eaglepoint.campus.ui.parking;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.eaglepoint.campus.CampusApp;
import com.eaglepoint.campus.R;
import com.eaglepoint.campus.data.entity.ParkingSpaceEntity;
import com.eaglepoint.campus.domain.security.ScopePolicy;
import com.eaglepoint.campus.domain.security.Session;
import com.eaglepoint.campus.domain.usecase.ParkingQueryUseCase;
import com.eaglepoint.campus.ui.common.TextAdapter;

import java.util.ArrayList;
import java.util.List;

public class ParkingActivity extends AppCompatActivity {
    @Override protected void onCreate(Bundle s) {
        super.onCreate(s);
        setContentView(R.layout.activity_list);
        RecyclerView rv = findViewById(R.id.list);
        rv.setLayoutManager(new LinearLayoutManager(this));
        TextAdapter adapter = new TextAdapter();
        rv.setAdapter(adapter);

        CampusApp.get().io().execute(() -> {
            ParkingQueryUseCase uc = new ParkingQueryUseCase(CampusApp.get().db(),
                    new ScopePolicy(CampusApp.get().db().users()));
            List<ParkingQueryUseCase.LotSpaces> groups = uc.list(Session.current());
            List<String> lines = new ArrayList<>();
            for (ParkingQueryUseCase.LotSpaces g : groups) {
                lines.add("LOT " + g.lot.name + " • school=" + g.lot.schoolId + " • cap=" + g.lot.capacity);
                for (ParkingSpaceEntity sp : g.spaces) lines.add("  " + sp.spaceCode + " • " + sp.status);
            }
            runOnUiThread(() -> adapter.submitList(lines));
        });
    }
}
