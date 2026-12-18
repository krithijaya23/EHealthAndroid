package com.aarogyarekha.ui.reminder;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.aarogyarekha.R;
import com.aarogyarekha.data.model.Reminder;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class RemindersAdapter extends RecyclerView.Adapter<RemindersAdapter.VH> {

    public interface OnDeleteListener { void onDelete(Reminder r); }
    public interface OnEditListener   { void onEdit(Reminder r);   }

    private List<Reminder> reminders;
    private final OnDeleteListener listener;
    private final OnEditListener editListener;

    public RemindersAdapter(List<Reminder> reminders, OnDeleteListener listener,
                            OnEditListener editListener) {
        this.reminders   = reminders;
        this.listener    = listener;
        this.editListener = editListener;
    }

    public void updateData(List<Reminder> data) {
        this.reminders = data;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_reminder, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        Reminder r = reminders.get(position);
        holder.tvTitle.setText(r.title);
        holder.tvDesc.setText(r.description != null ? r.description : "");
        holder.tvType.setText(r.type);
        holder.tvTime.setText(new SimpleDateFormat("dd MMM yyyy, hh:mm a",
                Locale.getDefault()).format(new Date(r.timeMillis)));
        holder.btnDelete.setOnClickListener(v -> { if (listener != null) listener.onDelete(r); });
        holder.btnEdit.setOnClickListener(v -> { if (editListener != null) editListener.onEdit(r); });
    }

    @Override
    public int getItemCount() { return reminders != null ? reminders.size() : 0; }

    static class VH extends RecyclerView.ViewHolder {
        TextView tvTitle, tvDesc, tvType, tvTime;
        ImageButton btnDelete, btnEdit;
        VH(@NonNull View v) {
            super(v);
            tvTitle   = v.findViewById(R.id.tv_reminder_title);
            tvDesc    = v.findViewById(R.id.tv_reminder_desc);
            tvType    = v.findViewById(R.id.tv_reminder_type);
            tvTime    = v.findViewById(R.id.tv_reminder_time);
            btnDelete = v.findViewById(R.id.btn_delete_reminder);
            btnEdit   = v.findViewById(R.id.btn_edit_reminder);
        }
    }
}
