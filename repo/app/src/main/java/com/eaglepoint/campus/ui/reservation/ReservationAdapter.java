package com.eaglepoint.campus.ui.reservation;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.eaglepoint.campus.R;
import com.eaglepoint.campus.data.entity.ReservationEntity;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class ReservationAdapter extends ListAdapter<ReservationEntity, ReservationAdapter.VH> {
    public interface Listener { void onTap(ReservationEntity r); }
    private final Listener listener;
    private static final SimpleDateFormat FMT = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);

    public ReservationAdapter(Listener l) {
        super(new DiffUtil.ItemCallback<ReservationEntity>() {
            @Override public boolean areItemsTheSame(@NonNull ReservationEntity a, @NonNull ReservationEntity b) { return a.id.equals(b.id); }
            @Override public boolean areContentsTheSame(@NonNull ReservationEntity a, @NonNull ReservationEntity b) {
                return a.state.equals(b.state) && a.optimisticLockVersion == b.optimisticLockVersion
                        && a.startTime == b.startTime && a.endTime == b.endTime;
            }
        });
        this.listener = l;
    }

    @NonNull @Override public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_reservation, parent, false);
        return new VH(v);
    }
    @Override public void onBindViewHolder(@NonNull VH h, int pos) {
        ReservationEntity r = getItem(pos);
        h.primary.setText(String.format(Locale.US, "%s • %s", r.reservationType, r.state));
        h.secondary.setText(String.format(Locale.US, "%s → %s • %s",
                FMT.format(new Date(r.startTime)), FMT.format(new Date(r.endTime)),
                r.resourceId == null ? "" : r.resourceId));
        h.itemView.setOnClickListener(v -> listener.onTap(r));
    }
    static class VH extends RecyclerView.ViewHolder {
        final TextView primary; final TextView secondary;
        VH(View v) { super(v); primary = v.findViewById(R.id.primary); secondary = v.findViewById(R.id.secondary); }
    }
}
