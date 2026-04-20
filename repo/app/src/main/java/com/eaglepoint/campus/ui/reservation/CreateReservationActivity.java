package com.eaglepoint.campus.ui.reservation;

import android.os.Bundle;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.eaglepoint.campus.CampusApp;
import com.eaglepoint.campus.R;
import com.eaglepoint.campus.data.entity.AssetEntity;
import com.eaglepoint.campus.data.entity.InventoryResourceEntity;
import com.eaglepoint.campus.data.entity.ParkingLotEntity;
import com.eaglepoint.campus.data.entity.ParkingSpaceEntity;
import com.eaglepoint.campus.data.entity.ServiceCounterEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.security.Session;
import com.eaglepoint.campus.domain.usecase.CreateReservationUseCase;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Type-aware reservation creator. Selecting the reservation type filters the resource selector
 * to the valid set for that type:
 *   parking         -> available parking spaces
 *   asset           -> inventory_resources with availableStock > 0
 *   service_counter -> open service_counters below capacity
 */
public class CreateReservationActivity extends AppCompatActivity {
    private ReservationsViewModel vm;
    private final List<String> resourceIds = new ArrayList<>();
    private final List<String> resourceLabels = new ArrayList<>();
    private String resourceType = "parking_space";

    @Override protected void onCreate(Bundle s) {
        super.onCreate(s);
        setContentView(R.layout.activity_create_reservation);
        vm = new ViewModelProvider(this).get(ReservationsViewModel.class);

        Spinner typeSpinner = findViewById(R.id.typeSpinner);
        Spinner resourceSpinner = findViewById(R.id.resourceSpinner);
        EditText classId = findViewById(R.id.classId);
        EditText durationMin = findViewById(R.id.durationMin);
        Button submit = findViewById(R.id.submitBtn);
        TextView status = findViewById(R.id.status);

        typeSpinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
                Arrays.asList("parking", "asset", "service_counter")));

        typeSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, android.view.View v, int pos, long id) {
                String t = (String) p.getItemAtPosition(pos);
                loadResourcesForType(t, resourceSpinner, status);
            }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });

        loadResourcesForType("parking", resourceSpinner, status);
        vm.status().observe(this, status::setText);

        submit.setOnClickListener(v -> {
            UserEntity me = Session.current();
            if (me == null) { status.setText("no session"); return; }
            int pos = resourceSpinner.getSelectedItemPosition();
            if (pos < 0 || pos >= resourceIds.size()) { status.setText("no resource available"); return; }
            String type = (String) typeSpinner.getSelectedItem();
            CreateReservationUseCase.Input in = new CreateReservationUseCase.Input();
            in.reservationType = type;
            in.resourceType = resourceType;
            in.resourceId = resourceIds.get(pos);
            in.schoolId = me.schoolId != null ? me.schoolId : "school-a";
            in.departmentId = me.departmentId;
            String cid = classId.getText().toString().trim();
            in.classId = cid.isEmpty() ? null : cid;
            int mins; try { mins = Integer.parseInt(durationMin.getText().toString().trim()); } catch (Exception e) { mins = 60; }
            in.startTime = System.currentTimeMillis() + 10 * 60_000L;
            in.endTime = in.startTime + mins * 60_000L;
            if (!CreateReservationUseCase.isCompatible(in.reservationType, in.resourceType)) {
                status.setText("incompatible type/resource");
                return;
            }
            vm.create(in, r -> { if (r.ok) finish(); });
        });
    }

    private void loadResourcesForType(String type, Spinner spinner, TextView status) {
        CampusApp.get().io().execute(() -> {
            UserEntity me = Session.current();
            String school = me != null && me.schoolId != null ? me.schoolId : "school-a";
            resourceIds.clear(); resourceLabels.clear();
            switch (type) {
                case "parking":
                    resourceType = "parking_space";
                    for (ParkingLotEntity lot : CampusApp.get().db().parking().lotsBySchool(school)) {
                        for (ParkingSpaceEntity sp : CampusApp.get().db().parking().spacesByLot(lot.id)) {
                            if (!"available".equals(sp.status)) continue;
                            resourceIds.add(sp.id);
                            resourceLabels.add(lot.name + " • " + sp.spaceCode);
                        }
                    }
                    break;
                case "asset":
                    resourceType = "asset";
                    for (InventoryResourceEntity inv : CampusApp.get().db().inventory().availableBySchool(school)) {
                        AssetEntity a = CampusApp.get().db().assets().findById(inv.assetId);
                        String title = a == null ? inv.assetId : a.title;
                        resourceIds.add(inv.id);
                        resourceLabels.add(title + " (" + inv.availableStock + "/" + inv.totalStock + ")");
                    }
                    break;
                case "service_counter":
                    resourceType = "service_counter";
                    for (ServiceCounterEntity sc : CampusApp.get().db().inventory().openBySchool(school)) {
                        if (sc.currentOccupancy >= sc.capacity) continue;
                        resourceIds.add(sc.id);
                        resourceLabels.add(sc.name + " [" + sc.currentOccupancy + "/" + sc.capacity + "]");
                    }
                    break;
                default:
                    break;
            }
            runOnUiThread(() -> {
                spinner.setAdapter(new ArrayAdapter<>(this,
                        android.R.layout.simple_spinner_dropdown_item, resourceLabels));
                if (resourceLabels.isEmpty()) status.setText("no " + type + " resources available");
            });
        });
    }
}
