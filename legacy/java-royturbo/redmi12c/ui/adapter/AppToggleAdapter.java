package com.royturbo.redmi12c.ui.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.SwitchCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.royturbo.redmi12c.R;
import com.royturbo.redmi12c.core.AppScanner;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Reusable app picker row adapter (Games Dock, Background Targets, Firewall Whitelist).
 */
public class AppToggleAdapter extends RecyclerView.Adapter<AppToggleAdapter.VH> {

    public interface OnToggleListener {
        void onToggle(AppScanner.AppEntry entry, boolean checked);
    }

    private final List<AppScanner.AppEntry> items = new ArrayList<>();
    private final Set<String> selected = new HashSet<>();
    private final OnToggleListener listener;

    public AppToggleAdapter(OnToggleListener listener) {
        this.listener = listener;
    }

    public void submitData(List<AppScanner.AppEntry> list, Set<String> selectedPackages) {
        items.clear();
        if (list != null) items.addAll(list);
        selected.clear();
        if (selectedPackages != null) selected.addAll(selectedPackages);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_app_toggle, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        AppScanner.AppEntry entry = items.get(position);
        holder.ivIcon.setImageDrawable(entry.icon);
        holder.tvName.setText(entry.label);
        holder.tvPkg.setText(entry.packageName);
        holder.tvGameBadge.setVisibility(entry.detectedGame ? View.VISIBLE : View.GONE);

        holder.swToggle.setOnCheckedChangeListener(null);
        boolean isChecked = selected.contains(entry.packageName);
        holder.swToggle.setChecked(isChecked);

        holder.swToggle.setOnCheckedChangeListener((buttonView, checked) -> {
            if (checked) {
                selected.add(entry.packageName);
            } else {
                selected.remove(entry.packageName);
            }
            if (listener != null) listener.onToggle(entry, checked);
        });

        holder.itemView.setOnClickListener(v -> holder.swToggle.toggle());
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        final ImageView ivIcon;
        final TextView tvName;
        final TextView tvPkg;
        final TextView tvGameBadge;
        final SwitchCompat swToggle;

        VH(@NonNull View itemView) {
            super(itemView);
            ivIcon = itemView.findViewById(R.id.ivAppIcon);
            tvName = itemView.findViewById(R.id.tvAppName);
            tvPkg = itemView.findViewById(R.id.tvAppPkg);
            tvGameBadge = itemView.findViewById(R.id.tvAppGameBadge);
            swToggle = itemView.findViewById(R.id.swAppToggle);
        }
    }
}
