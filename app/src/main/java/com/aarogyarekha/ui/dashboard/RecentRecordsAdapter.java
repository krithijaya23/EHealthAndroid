package com.aarogyarekha.ui.dashboard;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.aarogyarekha.R;
import com.aarogyarekha.data.model.MedicalRecord;
import java.util.List;

public class RecentRecordsAdapter extends RecyclerView.Adapter<RecentRecordsAdapter.VH> {

    public interface OnItemClickListener {
        void onItemClick(MedicalRecord record);
    }

    private List<MedicalRecord> records;
    private final OnItemClickListener listener;

    public RecentRecordsAdapter(List<MedicalRecord> records, OnItemClickListener listener) {
        this.records  = records;
        this.listener = listener;
    }

    public void updateData(List<MedicalRecord> newRecords) {
        this.records = newRecords;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_recent_record, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        MedicalRecord r = records.get(position);
        holder.tvTitle.setText(r.getDisplayTitle());

        // Build subtitle: doctor + date
        String doctor = (r.doctorName != null && !r.doctorName.isEmpty())
                ? "Dr. " + r.doctorName : "";
        String date = (r.visitDate != null)
                ? r.visitDate.substring(0, Math.min(10, r.visitDate.length())) : "";
        String meta = doctor.isEmpty() ? date : (date.isEmpty() ? doctor : doctor + " · " + date);
        holder.tvMeta.setText(meta);

        // Record type initial for icon
        String type = r.recordType != null ? r.recordType : "Other";
        String initial;
        switch (type) {
            case "Lab Report":        initial = "Lab"; break;
            case "Scan":              initial = "Scan"; break;
            case "Discharge Summary": initial = "DC"; break;
            case "Medical Bill":      initial = "Bill"; break;
            case "Vaccination":       initial = "Vac"; break;
            default:                  initial = "Rx"; break;
        }
        holder.tvTypeIcon.setText(initial);

        holder.itemView.setOnClickListener(v -> listener.onItemClick(r));
    }

    @Override
    public int getItemCount() { return records != null ? records.size() : 0; }

    static class VH extends RecyclerView.ViewHolder {
        TextView tvTitle, tvMeta, tvTypeIcon;
        VH(@NonNull View v) {
            super(v);
            tvTitle    = v.findViewById(R.id.tv_record_title);
            tvMeta     = v.findViewById(R.id.tv_record_meta);
            tvTypeIcon = v.findViewById(R.id.tv_type_icon);
        }
    }
}
