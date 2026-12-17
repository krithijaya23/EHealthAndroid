package com.aarogyarekha.ui.records;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.cardview.widget.CardView;
import androidx.recyclerview.widget.RecyclerView;
import com.aarogyarekha.R;
import com.aarogyarekha.data.model.MedicalRecord;
import java.util.List;

public class RecordsAdapter extends RecyclerView.Adapter<RecordsAdapter.VH> {

    public interface OnItemClickListener {
        void onItemClick(MedicalRecord record);
    }

    private List<MedicalRecord> records;
    private final OnItemClickListener listener;

    public RecordsAdapter(List<MedicalRecord> records, OnItemClickListener listener) {
        this.records  = records;
        this.listener = listener;
    }

    public void updateData(List<MedicalRecord> newData) {
        this.records = newData;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_record_card, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        MedicalRecord r = records.get(position);

        holder.tvTitle.setText(r.getDisplayTitle());
        holder.tvType.setText(r.recordType != null ? r.recordType : "Record");
        holder.tvDoctor.setText(r.doctorName != null && !r.doctorName.isEmpty()
                ? "Dr. " + r.doctorName : r.hospitalName != null ? r.hospitalName : "");
        holder.tvDate.setText(r.visitDate != null
                ? r.visitDate.substring(0, Math.min(10, r.visitDate.length())) : "");

        // Color-code by type
        int color = getTypeColor(r.recordType);
        holder.tvType.setBackgroundColor(color);
        holder.colorBar.setBackgroundColor(color);

        holder.itemView.setOnClickListener(v -> listener.onItemClick(r));
    }

    private int getTypeColor(String type) {
        if (type == null) return Color.parseColor("#64748B");
        switch (type) {
            case "Prescription":      return Color.parseColor("#2563EB");
            case "Lab Report":        return Color.parseColor("#7C3AED");
            case "Scan":              return Color.parseColor("#059669");
            case "Discharge Summary": return Color.parseColor("#D97706");
            case "Medical Bill":      return Color.parseColor("#0891B2");
            case "Vaccination":       return Color.parseColor("#DB2777");
            default:                  return Color.parseColor("#64748B");
        }
    }

    @Override
    public int getItemCount() { return records != null ? records.size() : 0; }

    static class VH extends RecyclerView.ViewHolder {
        TextView tvTitle, tvType, tvDoctor, tvDate;
        View colorBar;
        VH(@NonNull View v) {
            super(v);
            tvTitle  = v.findViewById(R.id.tv_record_title);
            tvType   = v.findViewById(R.id.tv_record_type);
            tvDoctor = v.findViewById(R.id.tv_record_doctor);
            tvDate   = v.findViewById(R.id.tv_record_date);
            colorBar = v.findViewById(R.id.view_color_bar);
        }
    }
}
