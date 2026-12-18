package com.aarogyarekha.ui.access;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.aarogyarekha.R;
import com.aarogyarekha.data.api.ApiClient;
import com.aarogyarekha.data.model.AccessControl;
import com.aarogyarekha.data.model.AccessListResponse;
import com.aarogyarekha.data.model.BaseResponse;
import com.aarogyarekha.data.model.ShareAccessRequest;
import com.aarogyarekha.databinding.ActivityAccessControlBinding;
import com.aarogyarekha.ui.records.UploadRecordActivity;
import com.aarogyarekha.utils.SessionManager;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** Screen 1 — Access Control: Shared By Me / Shared With Me, with manage + revoke. */
public class AccessControlActivity extends AppCompatActivity {

    public static final String EXTRA_SHARED_MODE = "shared_mode"; // "with_me" | "by_me"

    private ActivityAccessControlBinding binding;
    private AccessAdapter byMeAdapter, withMeAdapter;
    private final List<AccessControl> byMe = new ArrayList<>();
    private final List<AccessControl> withMe = new ArrayList<>();
    private boolean showingByMe = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAccessControlBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        byMeAdapter   = new AccessAdapter(byMe,   false);
        withMeAdapter = new AccessAdapter(withMe, true);
        binding.rvSharedByMe.setLayoutManager(new LinearLayoutManager(this));
        binding.rvSharedByMe.setAdapter(byMeAdapter);
        binding.rvSharedWithMe.setLayoutManager(new LinearLayoutManager(this));
        binding.rvSharedWithMe.setAdapter(withMeAdapter);

        binding.btnTabSharedByMe.setOnClickListener(v -> showSection(true));
        binding.btnTabSharedWithMe.setOnClickListener(v -> showSection(false));
        binding.btnGrantAccess.setOnClickListener(v ->
                startActivity(new Intent(this, GrantAccessActivity.class)));

        if ("with_me".equals(getIntent().getStringExtra(EXTRA_SHARED_MODE))) showSection(false);
        else showSection(true);
    }

    @Override
    protected void onResume() { super.onResume(); loadAll(); }

    private void showSection(boolean byMeSection) {
        showingByMe = byMeSection;
        binding.rvSharedByMe.setVisibility(byMeSection ? View.VISIBLE : View.GONE);
        binding.rvSharedWithMe.setVisibility(byMeSection ? View.GONE : View.VISIBLE);
        styleTab(binding.btnTabSharedByMe, byMeSection);
        styleTab(binding.btnTabSharedWithMe, !byMeSection);
        updateEmptyState();
    }

    private void styleTab(com.google.android.material.button.MaterialButton btn, boolean selected) {
        if (selected) {
            btn.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    getColor(R.color.primary)));
            btn.setTextColor(getColor(R.color.white));
        } else {
            btn.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    getColor(R.color.white)));
            btn.setTextColor(getColor(R.color.primary));
        }
    }

    private void loadAll() {
        SessionManager session = SessionManager.getInstance(this);
        binding.progressBar.setVisibility(View.VISIBLE);

        // Track both calls; hide progress when both complete
        final int[] pending = {2};

        ApiClient.getApiService().getGrantedAccess(session.getBearerToken())
                .enqueue(new retrofit2.Callback<AccessListResponse>() {
                    @Override public void onResponse(Call<AccessListResponse> call,
                                                    Response<AccessListResponse> response) {
                        if (binding == null) return;
                        byMe.clear();
                        if (response.isSuccessful() && response.body() != null
                                && response.body().accessList != null)
                            byMe.addAll(response.body().accessList);
                        byMeAdapter.notifyDataSetChanged();
                        pending[0]--;
                        if (pending[0] == 0) binding.progressBar.setVisibility(View.GONE);
                        updateEmptyState();
                    }
                    @Override public void onFailure(Call<AccessListResponse> call, Throwable t) {
                        if (binding == null) return;
                        pending[0]--;
                        if (pending[0] == 0) binding.progressBar.setVisibility(View.GONE);
                    }
                });

        ApiClient.getApiService().getSharedWithMe(session.getBearerToken())
                .enqueue(new retrofit2.Callback<AccessListResponse>() {
                    @Override public void onResponse(Call<AccessListResponse> call,
                                                    Response<AccessListResponse> response) {
                        if (binding == null) return;
                        withMe.clear();
                        if (response.isSuccessful() && response.body() != null
                                && response.body().accessList != null)
                            withMe.addAll(response.body().accessList);
                        withMeAdapter.notifyDataSetChanged();
                        pending[0]--;
                        if (pending[0] == 0) binding.progressBar.setVisibility(View.GONE);
                        updateEmptyState();
                    }
                    @Override public void onFailure(Call<AccessListResponse> call, Throwable t) {
                        if (binding == null) return;
                        pending[0]--;
                        if (pending[0] == 0) binding.progressBar.setVisibility(View.GONE);
                    }
                });
    }

    private void updateEmptyState() {
        List<AccessControl> current = showingByMe ? byMe : withMe;
        if (current.isEmpty()) {
            binding.tvEmptyAccess.setVisibility(View.VISIBLE);
            binding.tvEmptyAccess.setText(showingByMe
                    ? "You haven't shared any profile yet.\nTap \"+ Grant New Access\" below."
                    : "Nothing is shared with you yet.");
        } else {
            binding.tvEmptyAccess.setVisibility(View.GONE);
            if (!showingByMe) {
                // Count pending invitations so the user knows they need to accept
                int pendingCount = 0;
                for (AccessControl a : current) {
                    if (a.isPending() && !isReallyExpired(a.expiryDate)) pendingCount++;
                }
                if (pendingCount > 0) {
                    Toast.makeText(this,
                            pendingCount + " pending invitation(s) — tap to accept",
                            Toast.LENGTH_SHORT).show();
                }
            }
        }
    }

    // ── Manage dialog (Shared By Me) ─────────────────────────────────────────
    private void showManageDialog(AccessControl a) {
        String profileLabel = a.profileId != null ? a.profileId.displayName() : "All profiles";
        String expires = formatLocal(a.expiryDate);
        StringBuilder msg = new StringBuilder()
                .append("Recipient: ").append(a.recipientName()).append('\n')
                .append("Profile: ").append(profileLabel).append('\n')
                .append("Permissions: ").append(a.permissionSummary()).append('\n')
                .append("Expires: ").append(expires).append('\n')
                .append("Status: ").append(a.status != null ? a.status : "");

        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle("Manage Access")
                .setMessage(msg);

        if (a.isActive() || a.isPending()) {
            b.setNeutralButton("Permissions…", (d, w) -> showPermissionEditor(a));
        }
        if (a.status != null && !a.isRevoked()) {
            b.setPositiveButton("Revoke", (d, w) -> revoke(a));
        }
        b.setNegativeButton("Close", null).show();
    }

    private void showPermissionEditor(AccessControl a) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        wrap.setPadding(pad, pad / 2, pad, 0);

        android.widget.CheckBox cbView = new android.widget.CheckBox(this);
        cbView.setText("View records"); cbView.setChecked(a.canView);
        android.widget.CheckBox cbUp = new android.widget.CheckBox(this);
        cbUp.setText("Upload documents"); cbUp.setChecked(a.canUpload);
        android.widget.CheckBox cbEdit = new android.widget.CheckBox(this);
        cbEdit.setText("Edit records"); cbEdit.setChecked(a.canEdit);
        wrap.addView(cbView); wrap.addView(cbUp); wrap.addView(cbEdit);

        new AlertDialog.Builder(this)
                .setTitle("Update Permissions")
                .setView(wrap)
                .setPositiveButton("Save", (d, w) -> {
                    ShareAccessRequest body = new ShareAccessRequest();
                    body.canView   = cbView.isChecked();
                    body.canUpload = cbUp.isChecked();
                    body.canEdit   = cbEdit.isChecked();
                    ApiClient.getApiService()
                            .updateAccessPermissions(SessionManager.getInstance(this).getBearerToken(),
                                    a.id, body)
                            .enqueue(new retrofit2.Callback<com.aarogyarekha.data.model.AccessResponse>() {
                                @Override public void onResponse(Call<com.aarogyarekha.data.model.AccessResponse> call,
                                                                 Response<com.aarogyarekha.data.model.AccessResponse> response) {
                                    Toast.makeText(AccessControlActivity.this,
                                            response.isSuccessful() ? "Permissions updated" : "Update failed",
                                            Toast.LENGTH_SHORT).show();
                                    loadAll();
                                }
                                @Override public void onFailure(Call<com.aarogyarekha.data.model.AccessResponse> call, Throwable t) {
                                    Toast.makeText(AccessControlActivity.this, "Network error", Toast.LENGTH_SHORT).show();
                                }
                            });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void revoke(AccessControl a) {
        ApiClient.getApiService()
                .revokeAccess(SessionManager.getInstance(this).getBearerToken(), a.id)
                .enqueue(new retrofit2.Callback<BaseResponse>() {
                    @Override public void onResponse(Call<BaseResponse> call, Response<BaseResponse> response) {
                        Toast.makeText(AccessControlActivity.this,
                                response.isSuccessful() ? "Access revoked" : "Revoke failed",
                                Toast.LENGTH_SHORT).show();
                        loadAll();
                    }
                    @Override public void onFailure(Call<BaseResponse> call, Throwable t) {
                        Toast.makeText(AccessControlActivity.this, "Network error", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void acceptInvitation(AccessControl a) {
        // If the invitation is already expired locally, skip the network call
        // and explain clearly what the user needs to do.
        if (a.isExpired()) {
            new AlertDialog.Builder(this)
                    .setTitle("Invitation Expired")
                    .setMessage("This invitation expired on " + formatLocal(a.expiryDate) +
                            ".\n\nAsk the owner to create a new access grant for you.")
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }
        binding.progressBar.setVisibility(View.VISIBLE);
        ApiClient.getApiService()
                .acceptInvitation(SessionManager.getInstance(this).getBearerToken(), a.id)
                .enqueue(new retrofit2.Callback<BaseResponse>() {
                    @Override public void onResponse(Call<BaseResponse> call,
                                                    Response<BaseResponse> response) {
                        if (binding == null) return;
                        binding.progressBar.setVisibility(View.GONE);
                        if (response.isSuccessful() && response.body() != null
                                && response.body().success) {
                            Toast.makeText(AccessControlActivity.this,
                                    response.body().message != null
                                            ? response.body().message
                                            : "Access accepted — you can now view the shared profile",
                                    Toast.LENGTH_LONG).show();
                            loadAll();
                        } else {
                            // Parse error body (Retrofit returns null body on 4xx)
                            String msg = "Could not accept invitation";
                            try {
                                if (response.errorBody() != null) {
                                    String raw = response.errorBody().string();
                                    int start = raw.indexOf("\"message\":\"");
                                    if (start >= 0) {
                                        start += 11;
                                        int end = raw.indexOf("\"", start);
                                        if (end > start) msg = raw.substring(start, end);
                                    }
                                }
                            } catch (Exception ignored) {}
                            // Check for the specific "expired" error from the backend
                            if (msg.toLowerCase().contains("expir")) {
                                new AlertDialog.Builder(AccessControlActivity.this)
                                        .setTitle("Invitation Expired")
                                        .setMessage("This invitation has expired.\n\n" +
                                                "Ask the owner to create a new access grant for you.")
                                        .setPositiveButton("OK", null)
                                        .show();
                            } else {
                                Toast.makeText(AccessControlActivity.this,
                                        "Failed: " + msg, Toast.LENGTH_LONG).show();
                            }
                            loadAll();
                        }
                    }
                    @Override public void onFailure(Call<BaseResponse> call, Throwable t) {
                        if (binding == null) return;
                        binding.progressBar.setVisibility(View.GONE);
                        Toast.makeText(AccessControlActivity.this,
                                "Network error: " + t.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                });
    }

    static boolean isReallyExpired(String iso) {
        if (iso == null || iso.isEmpty()) return false;
        try {
            SimpleDateFormat in = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US);
            in.setTimeZone(TimeZone.getTimeZone("UTC"));
            Date d = in.parse(iso);
            return d != null && new Date().after(d);
        } catch (Exception ignored) {}
        try {
            SimpleDateFormat in = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
            in.setTimeZone(TimeZone.getTimeZone("UTC"));
            Date d = in.parse(iso);
            return d != null && new Date().after(d);
        } catch (Exception ignored) {}
        return false;
    }

    static String formatLocal(String iso) {
        if (iso == null || iso.isEmpty()) return "—";
        try {
            // Try with milliseconds first (most common from Mongoose)
            SimpleDateFormat in = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US);
            in.setTimeZone(TimeZone.getTimeZone("UTC"));
            Date d = in.parse(iso);
            SimpleDateFormat out = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault());
            return out.format(d);
        } catch (Exception ignored) {}
        try {
            // Fallback: without milliseconds
            SimpleDateFormat in = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
            in.setTimeZone(TimeZone.getTimeZone("UTC"));
            Date d = in.parse(iso);
            SimpleDateFormat out = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault());
            return out.format(d);
        } catch (Exception ignored) {}
        // Last resort: return trimmed ISO string
        return iso.length() > 16 ? iso.substring(0, 16).replace('T', ' ') : iso;
    }

    // ── Shared card adapter ──────────────────────────────────────────────────
    class AccessAdapter extends RecyclerView.Adapter<AccessAdapter.VH> {
        private final List<AccessControl> list;
        private final boolean sharedWithMe;

        AccessAdapter(List<AccessControl> list, boolean sharedWithMe) {
            this.list = list; this.sharedWithMe = sharedWithMe;
        }

        @Override public VH onCreateViewHolder(ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_access_card, parent, false);
            return new VH(v);
        }

        @Override public void onBindViewHolder(VH h, int position) {
            AccessControl a = list.get(position);

            h.title.setText(sharedWithMe
                    ? a.ownerName() + " shared a profile with you"
                    : "Shared with " + a.recipientName());

            h.profile.setText(a.profileId != null
                    ? "Profile: " + a.profileId.displayName()
                    : "Profile: All profiles");

            // Include recipient role on Shared-By-Me cards (backend populates targetUserId.role)
            if (sharedWithMe) {
                h.permissions.setText("Permissions: " + a.permissionSummary());
            } else {
                String role = a.targetUserId != null ? a.targetUserId.role : null;
                String roleLabel = "doctor".equals(role) ? "Doctor" : "Family member";
                h.permissions.setText("Role: " + roleLabel + " · Permissions: " + a.permissionSummary());
            }
            h.expiry.setText("Expires: " + formatLocal(a.expiryDate));

            int bg, fg;
            String label;
            // A grant can be pending AND past its expiryDate simultaneously —
            // show it as expired in that case so the user understands it can't be accepted.
            boolean reallyExpired = a.expiryDate != null && !a.expiryDate.isEmpty()
                    && formatLocal(a.expiryDate).equals("—") == false
                    && isReallyExpired(a.expiryDate);
            if (reallyExpired && a.isPending()) {
                // Pending but expired — treat as expired for display
                bg = 0xFF94A3B8; fg = Color.WHITE; label = " EXPIRED ";
            } else if (a.isPending())  { bg = 0xFFD97706; fg = Color.WHITE; label = " PENDING "; }
            else if (a.isActive()) { bg = 0xFF059669; fg = Color.WHITE; label = " ACTIVE "; }
            else if (a.isExpired()) { bg = 0xFF94A3B8; fg = Color.WHITE; label = " EXPIRED "; }
            else { bg = 0xFFDC2626; fg = Color.WHITE; label = " REVOKED "; }
            h.status.setBackgroundColor(bg);
            h.status.setTextColor(fg);
            h.status.setText(label);

            h.action.setOnClickListener(v -> {
                if (sharedWithMe) {
                    boolean expired = reallyExpired || a.isExpired();
                    if (expired) {
                        new AlertDialog.Builder(AccessControlActivity.this)
                                .setTitle("Invitation Expired")
                                .setMessage("This invitation expired on " + formatLocal(a.expiryDate) +
                                        ".\n\nAsk the owner to create a new access grant.")
                                .setPositiveButton("OK", null)
                                .show();
                    } else if (a.isPending()) {
                        acceptInvitation(a);
                    } else if (a.isActive()) {
                        openSharedProfile(a);
                    } else {
                        Toast.makeText(AccessControlActivity.this,
                                "Access is " + a.status, Toast.LENGTH_SHORT).show();
                    }
                } else {
                    showManageDialog(a);
                }
            });
        }

        @Override public int getItemCount() { return list.size(); }

        class VH extends RecyclerView.ViewHolder {
            TextView title, profile, permissions, expiry, status;
            ImageButton action;
            VH(View v) {
                super(v);
                title = v.findViewById(R.id.tv_access_title);
                profile = v.findViewById(R.id.tv_access_profile);
                permissions = v.findViewById(R.id.tv_access_permissions);
                expiry = v.findViewById(R.id.tv_access_expiry);
                status = v.findViewById(R.id.tv_access_status);
                action = v.findViewById(R.id.btn_access_action);
            }
        }
    }

    private void openSharedProfile(AccessControl a) {
        if (a.profileId == null || a.profileId.id == null) {
            Toast.makeText(this, "This grant is account-level — no single profile to open", Toast.LENGTH_LONG).show();
            return;
        }
        Intent intent = new Intent(this, SharedProfileActivity.class);
        intent.putExtra(SharedProfileActivity.EXTRA_OWNER_USER_ID, a.ownerUserId != null ? a.ownerUserId.id : null);
        intent.putExtra(SharedProfileActivity.EXTRA_OWNER_NAME, a.ownerName());
        intent.putExtra(SharedProfileActivity.EXTRA_PROFILE_ID, a.profileId.id);
        intent.putExtra(SharedProfileActivity.EXTRA_PROFILE_NAME, a.profileId.displayName());
        intent.putExtra(SharedProfileActivity.EXTRA_CAN_UPLOAD, a.canUpload);
        intent.putExtra(SharedProfileActivity.EXTRA_CAN_EDIT, a.canEdit);
        intent.putExtra(SharedProfileActivity.EXTRA_EXPIRY, formatLocal(a.expiryDate));
        startActivity(intent);
    }

    @Override public boolean onSupportNavigateUp() { onBackPressed(); return true; }
}
