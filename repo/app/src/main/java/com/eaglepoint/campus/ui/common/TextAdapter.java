package com.eaglepoint.campus.ui.common;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.eaglepoint.campus.R;

/** RecyclerView + DiffUtil adapter for simple text lines. */
public class TextAdapter extends ListAdapter<String, TextAdapter.VH> {
    public TextAdapter() {
        super(new DiffUtil.ItemCallback<String>() {
            @Override public boolean areItemsTheSame(@NonNull String a, @NonNull String b) { return a.equals(b); }
            @Override public boolean areContentsTheSame(@NonNull String a, @NonNull String b) { return a.equals(b); }
        });
    }
    @NonNull @Override public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_text, parent, false);
        return new VH(v);
    }
    @Override public void onBindViewHolder(@NonNull VH holder, int pos) {
        holder.text.setText(getItem(pos));
    }
    static class VH extends RecyclerView.ViewHolder {
        final TextView text;
        VH(View v) { super(v); text = v.findViewById(R.id.text); }
    }
}
