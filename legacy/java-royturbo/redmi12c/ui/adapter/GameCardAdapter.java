package com.royturbo.redmi12c.ui.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.royturbo.redmi12c.R;
import com.royturbo.redmi12c.core.AppScanner;

import java.util.ArrayList;
import java.util.List;

/**
 * Horizontal Game Dock cards with 1-tap Turbo Launch.
 */
public class GameCardAdapter extends RecyclerView.Adapter<GameCardAdapter.VH> {

    public interface OnLaunchListener {
        void onLaunchGame(AppScanner.AppEntry entry);
    }

    private final List<AppScanner.AppEntry> items = new ArrayList<>();
    private final OnLaunchListener listener;
    private int launchBtnRes = R.drawable.bg_btn_cyber_primary;

    public GameCardAdapter(OnLaunchListener listener) {
        this.listener = listener;
    }

    public void submitList(List<AppScanner.AppEntry> list) {
        items.clear();
        if (list != null) items.addAll(list);
        notifyDataSetChanged();
    }

    public void setLaunchButtonBackground(int drawableRes) {
        this.launchBtnRes = drawableRes;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_game_card, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        AppScanner.AppEntry entry = items.get(position);
        holder.ivIcon.setImageDrawable(entry.icon);
        holder.tvName.setText(entry.label);
        holder.btnLaunch.setBackgroundResource(launchBtnRes);
        holder.btnLaunch.setOnClickListener(v -> {
            if (listener != null) listener.onLaunchGame(entry);
        });
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onLaunchGame(entry);
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        final ImageView ivIcon;
        final TextView tvName;
        final TextView btnLaunch;

        VH(@NonNull View itemView) {
            super(itemView);
            ivIcon = itemView.findViewById(R.id.ivGameIcon);
            tvName = itemView.findViewById(R.id.tvGameName);
            btnLaunch = itemView.findViewById(R.id.btnLaunchGame);
        }
    }
}
