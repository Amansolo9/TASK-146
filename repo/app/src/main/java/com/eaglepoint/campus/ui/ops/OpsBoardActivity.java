package com.eaglepoint.campus.ui.ops;

import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.eaglepoint.campus.CampusApp;
import com.eaglepoint.campus.R;
import com.eaglepoint.campus.data.entity.OperationTaskEntity;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.Result;
import com.eaglepoint.campus.domain.security.Session;
import com.eaglepoint.campus.domain.usecase.OpsBoardUseCase;
import com.eaglepoint.campus.ui.ServiceLocator;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Ops board UI. Renders queued/hold/fire/rush tasks and exposes per-row transition actions so
 * users can move tasks through the workflow (hold/fire/rush/cancel). Print enqueue for fire/rush
 * is handled transparently by {@link OpsBoardUseCase}.
 */
public class OpsBoardActivity extends AppCompatActivity {
    private RecyclerView rv;
    private OpsAdapter adapter;
    private final AtomicBoolean inFlight = new AtomicBoolean(false);

    @Override protected void onCreate(Bundle s) {
        super.onCreate(s);
        setContentView(R.layout.activity_list);
        rv = findViewById(R.id.list);
        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new OpsAdapter(this::onActionChosen);
        rv.setAdapter(adapter);
        refresh();
    }

    private void refresh() {
        CampusApp.get().io().execute(() -> {
            UserEntity me = Session.current();
            List<OperationTaskEntity> rows = ServiceLocator.opsBoard().board(me);
            runOnUiThread(() -> adapter.submit(rows));
        });
    }

    private void onActionChosen(OperationTaskEntity task, String action) {
        if (!inFlight.compareAndSet(false, true)) return; // duplicate-tap guard
        CampusApp.get().io().execute(() -> {
            UserEntity me = Session.current();
            Result<OperationTaskEntity> r = ServiceLocator.opsBoard().transition(me, task.id, action);
            runOnUiThread(() -> {
                inFlight.set(false);
                Toast.makeText(this, r.ok ? (action + " OK")
                        : (r.error.code + ": " + r.error.message), Toast.LENGTH_SHORT).show();
                refresh();
            });
        });
    }

    // ── adapter ──────────────────────────────────────────
    interface OnAction { void invoke(OperationTaskEntity t, String action); }

    static class OpsAdapter extends RecyclerView.Adapter<OpsAdapter.VH> {
        private final List<OperationTaskEntity> items = new ArrayList<>();
        private final OnAction onAction;
        OpsAdapter(OnAction on) { this.onAction = on; }

        void submit(List<OperationTaskEntity> rows) {
            items.clear(); items.addAll(rows); notifyDataSetChanged();
        }

        @Override public VH onCreateViewHolder(ViewGroup parent, int viewType) {
            LinearLayout root = new LinearLayout(parent.getContext());
            root.setOrientation(LinearLayout.VERTICAL);
            root.setLayoutParams(new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            int pad = dp(parent, 12);
            root.setPadding(pad, pad, pad, pad);
            TextView tv = new TextView(parent.getContext());
            tv.setId(android.R.id.text1);
            root.addView(tv);
            LinearLayout actions = new LinearLayout(parent.getContext());
            actions.setId(android.R.id.text2);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            root.addView(actions);
            return new VH(root, tv, actions);
        }

        @Override public void onBindViewHolder(VH h, int pos) {
            OperationTaskEntity t = items.get(pos);
            h.text.setText("[" + t.priority + "/" + t.sequenceNo + "] " + t.category + " • " + t.state
                    + " • " + (t.title == null ? "" : t.title));
            h.actions.removeAllViews();
            for (String action : allowedFrom(t.state)) {
                Button b = new Button(h.itemView.getContext());
                b.setText(action);
                b.setTag(action);
                b.setOnClickListener(v -> {
                    b.setEnabled(false);
                    onAction.invoke(t, action);
                });
                h.actions.addView(b);
            }
        }

        private List<String> allowedFrom(String state) {
            if ("queued".equals(state)) return Arrays.asList("hold","fire","rush","cancel");
            if ("hold".equals(state))   return Arrays.asList("queued","fire","rush","cancel");
            if ("fire".equals(state))   return Arrays.asList("rush","done","cancel");
            if ("rush".equals(state))   return Arrays.asList("done","cancel");
            return java.util.Collections.emptyList();
        }

        @Override public int getItemCount() { return items.size(); }

        private static int dp(View v, int d) {
            return (int) (d * v.getResources().getDisplayMetrics().density);
        }

        static class VH extends RecyclerView.ViewHolder {
            final TextView text; final LinearLayout actions;
            VH(View root, TextView text, LinearLayout actions) { super(root); this.text = text; this.actions = actions; }
        }
    }
}
