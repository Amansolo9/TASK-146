package com.eaglepoint.campus.ui.masterdata;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.eaglepoint.campus.CampusApp;
import com.eaglepoint.campus.R;
import com.eaglepoint.campus.data.entity.AssetEntity;
import com.eaglepoint.campus.domain.security.ScopePolicy;
import com.eaglepoint.campus.domain.security.Session;
import com.eaglepoint.campus.domain.usecase.AssetQueryUseCase;
import com.eaglepoint.campus.ui.common.TextAdapter;

import java.util.ArrayList;
import java.util.List;

public class MasterDataActivity extends AppCompatActivity {
    @Override protected void onCreate(Bundle s) {
        super.onCreate(s);
        setContentView(R.layout.activity_list);
        RecyclerView rv = findViewById(R.id.list);
        rv.setLayoutManager(new LinearLayoutManager(this));
        TextAdapter adapter = new TextAdapter();
        rv.setAdapter(adapter);

        CampusApp.get().io().execute(() -> {
            AssetQueryUseCase uc = new AssetQueryUseCase(CampusApp.get().db(),
                    new ScopePolicy(CampusApp.get().db().users()));
            List<AssetEntity> rows = uc.list(Session.current(), 500, 0);
            List<String> lines = new ArrayList<>();
            for (AssetEntity a : rows) lines.add(a.assetTag + " • " + a.title + " • " + a.lifecycleStatus + " • " + a.schoolId);
            runOnUiThread(() -> adapter.submitList(lines));
        });
    }
}
