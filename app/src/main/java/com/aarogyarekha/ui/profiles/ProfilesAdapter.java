package com.aarogyarekha.ui.profiles;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.aarogyarekha.R;
import com.aarogyarekha.data.model.FamilyProfile;
import java.util.List;

public class ProfilesAdapter extends RecyclerView.Adapter<ProfilesAdapter.VH> {

    public interface OnProfileClickListener  { void onProfileClick(FamilyProfile p); }
    public interface OnProfileEditListener   { void onProfileEdit(FamilyProfile p); }
    public interface OnProfileDeleteListener { void onProfileDelete(FamilyProfile p); }

    private List<FamilyProfile> profiles;
    private final OnProfileClickListener  clickListener;
    private final OnProfileEditListener   editListener;
    private final OnProfileDeleteListener deleteListener;

    public ProfilesAdapter(List<FamilyProfile> profiles,
                           OnProfileClickListener click,
                           OnProfileEditListener edit,
                           OnProfileDeleteListener delete) {
        this.profiles       = profiles;
        this.clickListener  = click;
        this.editListener   = edit;
        this.deleteListener = delete;
    }

    public void updateData(List<FamilyProfile> data) {
        this.profiles = data;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_profile_card, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        FamilyProfile p = profiles.get(position);

        // Avatar initial — use first letter of ACTUAL name, fall back to profile name
        String nameForInitial = (p.actualName != null && !p.actualName.isEmpty())
                ? p.actualName : p.profileName;
        h.tvInitial.setText((nameForInitial != null && !nameForInitial.isEmpty())
                ? nameForInitial.substring(0, 1).toUpperCase() : "?");

        // Display actual name as primary label
        String displayName = (p.actualName != null && !p.actualName.isEmpty())
                ? p.actualName : p.profileName;
        h.tvActual.setText(displayName != null ? displayName : "");

        h.tvDefault.setVisibility(p.isDefaultProfile ? View.VISIBLE : View.GONE);

        String gender = p.gender     != null ? p.gender     : "—";
        String blood  = p.bloodGroup != null ? p.bloodGroup : "—";
        h.tvDetails.setText(p.age + " yrs • " + gender + " • " + blood);
        h.tvRelationship.setText(p.relationship != null ? p.relationship : "");

        h.itemView.setOnClickListener(v -> { if (clickListener != null) clickListener.onProfileClick(p); });
        h.btnEdit.setOnClickListener(v -> { if (editListener != null) editListener.onProfileEdit(p); });
        h.btnDelete.setOnClickListener(v -> { if (deleteListener != null) deleteListener.onProfileDelete(p); });

        // Hide delete for default "Self" profile to prevent accidental removal
        h.btnDelete.setVisibility(p.isDefaultProfile ? View.GONE : View.VISIBLE);
    }

    @Override
    public int getItemCount() { return profiles != null ? profiles.size() : 0; }

    static class VH extends RecyclerView.ViewHolder {
        TextView    tvInitial, tvActual, tvDetails, tvRelationship, tvDefault;
        ImageButton btnEdit, btnDelete;

        VH(@NonNull View v) {
            super(v);
            tvInitial     = v.findViewById(R.id.tv_profile_name);
            tvActual      = v.findViewById(R.id.tv_actual_name);
            tvDetails     = v.findViewById(R.id.tv_profile_details);
            tvRelationship = v.findViewById(R.id.tv_relationship);
            tvDefault     = v.findViewById(R.id.tv_default_badge);
            btnEdit       = v.findViewById(R.id.btn_edit_profile);
            btnDelete     = v.findViewById(R.id.btn_delete_profile);
        }
    }
}
