package com.royturbo.redmi12c.ui.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.royturbo.redmi12c.R;
import com.royturbo.redmi12c.core.AppScanner;

import java.util.ArrayList;
import java.util.List;

/**
 * Adapter daftar game pada dashboard Game Space.
 */
public class GameAdapter extends RecyclerView.Adapter<GameAdapter.GameViewHolder> {

    public interface OnGameLaunchListener {
        void onLaunch(AppScanner.AppEntry game);
    }

    private final List<AppScanner.AppEntry> items = new ArrayList<>();
    private final OnGameLaunchListener listener;

    public GameAdapter(OnGameLaunchListener listener) {
        this.listener = listener;
    }

    public void submitList(List<AppScanner.AppEntry> games) {
        items.clear();
        if (games != null) {
            items.addAll(games);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public GameViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_game, parent, false);
        return new GameViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull GameViewHolder holder, int position) {
        AppScanner.AppEntry entry = items.get(position);
        holder.imgIcon.setImageDrawable(entry.icon);
        holder.tvName.setText(entry.appName);
        holder.tvPackage.setText(entry.packageName);
        holder.btnLaunch.setOnClickListener(v -> {
            if (listener != null) {
                listener.onLaunch(entry);
            }
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static final class GameViewHolder extends RecyclerView.ViewHolder {
        final ImageView imgIcon;
        final TextView tvName;
        final TextView tvPackage;
        final Button btnLaunch;

        GameViewHolder(@NonNull View itemView) {
            super(itemView);
            imgIcon = itemView.findViewById(R.id.img_game_icon);
            tvName = itemView.findViewById(R.id.tv_game_name);
            tvPackage = itemView.findViewById(R.id.tv_game_package);
            btnLaunch = itemView.findViewById(R.id.btn_launch_game);
        }
    }
}
