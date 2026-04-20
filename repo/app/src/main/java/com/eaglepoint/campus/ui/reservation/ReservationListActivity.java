package com.eaglepoint.campus.ui.reservation;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.ToggleButton;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.eaglepoint.campus.R;
import com.eaglepoint.campus.data.entity.ReservationEntity;
import com.eaglepoint.campus.domain.security.Session;
import com.eaglepoint.campus.domain.usecase.ReservationQueryUseCase;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Mobile-first reservation list with quick filters and search. */
public class ReservationListActivity extends AppCompatActivity {
    private ReservationsViewModel vm;
    private ReservationAdapter adapter;
    private final ReservationQueryUseCase.Filter filter = new ReservationQueryUseCase.Filter();
    private String searchText = "";

    @Override protected void onCreate(Bundle s) {
        super.onCreate(s);
        setContentView(R.layout.activity_reservations);
        vm = new ViewModelProvider(this).get(ReservationsViewModel.class);

        RecyclerView rv = findViewById(R.id.list);
        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new ReservationAdapter(this::openDetail);
        rv.setAdapter(adapter);

        TextView status = findViewById(R.id.status);
        vm.status().observe(this, status::setText);

        vm.items().observe(this, list -> adapter.submitList(filterLocal(list)));

        Spinner spinner = findViewById(R.id.stateFilter);
        List<String> states = Arrays.asList("(any)", "draft", "confirmed", "rescheduled",
                "checked_in", "checked_out", "canceled", "timed_out", "breach");
        spinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, states));
        spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View v, int pos, long id) {
                filter.state = pos == 0 ? null : states.get(pos);
                refresh();
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });

        ToggleButton mine = findViewById(R.id.mineOnly);
        mine.setOnCheckedChangeListener((v, checked) -> { filter.onlyMine = checked; refresh(); });

        EditText searchBox = findViewById(R.id.searchBox);
        searchBox.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {
                searchText = s == null ? "" : s.toString().trim().toLowerCase(Locale.US);
                adapter.submitList(filterLocal(vm.items().getValue()));
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        ((Button) findViewById(R.id.newBtn)).setOnClickListener(v ->
                startActivity(new Intent(this, CreateReservationActivity.class)));

        if (Session.current() == null) { finish(); return; }
        refresh();
    }

    @Override protected void onResume() { super.onResume(); refresh(); }

    private void refresh() { vm.refresh(filter); }

    private List<ReservationEntity> filterLocal(List<ReservationEntity> list) {
        if (list == null) return java.util.Collections.emptyList();
        if (searchText.isEmpty()) return list;
        java.util.List<ReservationEntity> out = new java.util.ArrayList<>();
        for (ReservationEntity r : list) {
            String hay = (r.resourceId + " " + r.reservationType + " " + r.state).toLowerCase(Locale.US);
            if (hay.contains(searchText)) out.add(r);
        }
        return out;
    }

    private void openDetail(ReservationEntity r) {
        Intent i = new Intent(this, ReservationDetailActivity.class);
        i.putExtra("id", r.id);
        startActivity(i);
    }
}
