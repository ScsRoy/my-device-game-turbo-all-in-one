package com.royturbo.redmi12c.ui.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.royturbo.redmi12c.R;
import com.royturbo.redmi12c.core.AppScanner;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Adapter daftar aplikasi untuk pemilihan blokir di Local Firewall (VpnService).
 */
public class FirewallAppAdapter extends RecyclerView.Adapter<FirewallAppAdapter.AppViewHolder> {

    public interface OnSelectionChangedListener {
        void onSelectionChanged(int count);
    }

    private final List<AppScanner.AppEntry> items = new ArrayList<>();
    private final Set<String> blockedPackages = new HashSet<>();
    private final OnSelectionChangedListener listener;

    public FirewallAppAdapter(OnSelectionChangedListener listener) {
        this.listener = listener;
    }

    public void submitList(List<AppScanner.AppEntry> apps, Set<String> initialBlocked) {
        items.clear();
        blockedPackages.clear();
        if (apps != null) {
            items.addAll(apps);
        }
        if (initialBlocked != null) {
            blockedPackages.addAll(initialBlocked);
        }
        notifyDataSetChanged();
        if (listener != null) {
            listener.onSelectionChanged(blockedPackages.size());
        }
    }

    public Set<String> getBlockedPackages() {
        return new HashSet<>(blockedPackages);
    }

    @NonNull
    @Override
    public AppViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_firewall_app, parent, false);
        return new AppViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull AppViewHolder holder, int position) {
        AppScanner.AppEntry entry = items.get(position);
        holder.imgIcon.setImageDrawable(entry.icon);
        holder.tvName.setText(entry.isGame ? entry.appName + "  [GAME]" : entry.appName);
        holder.tvPackage.setText(entry.packageName);

        holder.cbBlock.setOnCheckedChangeListener(null);
        holder.cbBlock.setChecked(blockedPackages.contains(entry.packageName));
        holder.cbBlock.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked) {
                blockedPackages.add(entry.packageName);
            } else {
                blockedPackages.remove(entry.packageName);
            }
            if (listener != null) {
                listener.onSelectionChanged(blockedPackages.size());
            }
        });
        holder.itemView.setOnClickListener(v -> holder.cbBlock.toggle());
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static final class AppViewHolder extends RecyclerView.ViewHolder {
        final ImageView imgIcon;
        final TextView tvName;
        final TextView tvPackage;
        final CheckBox cbBlock;

        AppViewHolder(@NonNull View itemView) {
            super(itemView);
            imgIcon = itemView.findViewById(R.id.img_app_icon);
            tvName = itemView.findViewById(R.id.tv_app_name);
            tvPackage = itemView.findViewById(R.id.tv_app_package);
            cbBlock = itemView.findViewById(R.id.cb_block_app);
        }
    }
}
