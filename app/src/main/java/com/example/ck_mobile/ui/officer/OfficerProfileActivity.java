package com.example.ck_mobile.ui.officer;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.ck_mobile.R;
import com.example.ck_mobile.repository.BankDataRepository;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.google.android.material.card.MaterialCardView;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;

import java.util.List;

public class OfficerProfileActivity extends BaseSecureActivity {
    private BankDataRepository repository;
    private TextView tvEmployee;
    private TextView tvName;
    private TextView tvRole;
    private TextView tvDepartment;
    private TextView tvShift;
    private TextView tvKpi1;
    private TextView tvKpi2;
    private TextView tvKpi3;
    private LinearLayout auditContainer;
    private View sectionAudit;
    private View sectionProfile;

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_OFFICER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_audit_log_profile);
        repository = new BankDataRepository();

        tvEmployee = findViewById(R.id.tv_officer_profile_employee);
        tvName = findViewById(R.id.tv_officer_profile_name);
        tvRole = findViewById(R.id.tv_officer_profile_role);
        tvDepartment = findViewById(R.id.tv_officer_profile_department);
        tvShift = findViewById(R.id.tv_officer_profile_shift);
        tvKpi1 = findViewById(R.id.tv_officer_profile_kpi_1);
        tvKpi2 = findViewById(R.id.tv_officer_profile_kpi_2);
        tvKpi3 = findViewById(R.id.tv_officer_profile_kpi_3);
        auditContainer = findViewById(R.id.officer_audit_list_container);
        sectionAudit = findViewById(R.id.section_audit);
        sectionProfile = findViewById(R.id.section_profile);

        setText(tvEmployee, "Đang tải...");
        setText(tvName, "Đang tải...");
        setText(tvRole, "Nhân viên ngân hàng");
        setText(tvDepartment, "Chưa cập nhật bộ phận");
        setText(tvShift, "Chưa có dữ liệu ca làm");
        View shiftBadge = findViewById(R.id.layout_officer_on_shift_badge);
        if (shiftBadge != null) shiftBadge.setVisibility(View.GONE);
        setText(tvKpi1, "—");
        setText(tvKpi2, "—");
        setText(tvKpi3, "—");
        if (auditContainer != null) auditContainer.removeAllViews();

        bindTabs();
        OfficerNavigation.bind(this);
        bindActions();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (repository != null) {
            loadProfile();
            loadAuditLogs();
        }
    }

    private void bindTabs() {
        View auditTab = findViewById(R.id.btn_tab_audit);
        View profileTab = findViewById(R.id.btn_tab_profile);
        if (auditTab != null) auditTab.setOnClickListener(v -> showSection(true));
        if (profileTab != null) profileTab.setOnClickListener(v -> showSection(false));
        showSection(true);
    }

    private void showSection(boolean showAudit) {
        if (sectionAudit != null) sectionAudit.setVisibility(showAudit ? View.VISIBLE : View.GONE);
        if (sectionProfile != null) sectionProfile.setVisibility(showAudit ? View.GONE : View.VISIBLE);
    }

    private void bindActions() {
        View handover = findViewById(R.id.btn_handover);
        View overlay = findViewById(R.id.modal_handover_overlay);
        View confirm = findViewById(R.id.btn_modal_handover_confirm);
        View cancel = findViewById(R.id.btn_modal_handover_cancel);

        if (handover != null && overlay != null) {
            handover.setOnClickListener(v -> overlay.setVisibility(View.VISIBLE));
        }
        if (cancel != null && overlay != null) {
            cancel.setOnClickListener(v -> overlay.setVisibility(View.GONE));
        }
        if (confirm != null && overlay != null) {
            confirm.setOnClickListener(v -> {
                overlay.setVisibility(View.GONE);
                FirebaseUser user = auth.getCurrentUser();
                showLogoutConfirmDialog(user != null ? user.getEmail() : null);
            });
        }

        View changePassword = findViewById(R.id.btn_change_password);
        if (changePassword != null) changePassword.setOnClickListener(v ->
                AuthSessionHelper.showDevelopingToast(this));
    }

    private void loadProfile() {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) return;
        repository.getProfile(user.getUid(), new BankDataRepository.ProfileCallback() {
            @Override
            public void onSuccess(DocumentSnapshot profile, DocumentSnapshot kyc) {
                if (isFinishing() || isDestroyed()) return;
                String email = profile.getString("email");
                setText(tvEmployee, email == null ? user.getEmail() : "Tài khoản: " + email);
                setText(tvName, profile.getString("fullName"));
                setText(tvRole, "Nhân viên ngân hàng • OFFICER");
                setText(tvDepartment, profile.getString("address") == null
                        ? "Bộ phận: Chưa cập nhật"
                        : "Địa điểm hồ sơ: " + profile.getString("address"));
                setText(tvShift, "Ca làm: Chưa có dữ liệu trong Firestore");
                View shiftBadge = findViewById(R.id.layout_officer_on_shift_badge);
                if (shiftBadge != null) shiftBadge.setVisibility(View.GONE);
            }

            @Override
            public void onError(String message) {
                if (!isFinishing() && !isDestroyed()) {
                    Toast.makeText(OfficerProfileActivity.this, message, Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    private void loadAuditLogs() {
        repository.getRecentAuditLogs(20, new BankDataRepository.AuditCallback() {
            @Override
            public void onSuccess(List<BankDataRepository.AuditRecord> records) {
                if (isFinishing() || isDestroyed() || auditContainer == null) return;
                auditContainer.removeAllViews();
                if (records == null || records.isEmpty()) {
                    addAuditMessage("Firestore chưa có nhật ký kiểm toán.");
                    return;
                }
                for (BankDataRepository.AuditRecord record : records) {
                    MaterialCardView card = new MaterialCardView(OfficerProfileActivity.this);
                    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    params.bottomMargin = dp(8);
                    card.setLayoutParams(params);
                    card.setRadius(dp(10));
                    card.setCardElevation(dp(1));
                    card.setCardBackgroundColor(ContextCompat.getColor(
                            OfficerProfileActivity.this, R.color.tdt_surface_container_lowest));

                    LinearLayout content = new LinearLayout(OfficerProfileActivity.this);
                    content.setOrientation(LinearLayout.VERTICAL);
                    content.setPadding(dp(12), dp(10), dp(12), dp(10));

                    TextView title = new TextView(OfficerProfileActivity.this);
                    title.setText(actionLabel(record.action) + " • " + record.targetType);
                    title.setTextColor(ContextCompat.getColor(
                            OfficerProfileActivity.this, R.color.tdt_text_primary));
                    title.setTextSize(14);
                    title.setTypeface(null, android.graphics.Typeface.BOLD);
                    content.addView(title);

                    addDetail(content, record.detail);
                    addDetail(content, "Mã đối tượng: " + record.targetId);
                    addDetail(content, "Thời gian: " + record.createdAt);
                    card.addView(content);
                    auditContainer.addView(card);
                }
            }

            @Override
            public void onError(String message) {
                if (auditContainer != null) {
                    auditContainer.removeAllViews();
                    addAuditMessage("Không thể tải nhật ký: " + message);
                }
            }
        });
    }

    private String actionLabel(String action) {
        if ("CREATE_CUSTOMER".equalsIgnoreCase(action)) return "Tạo hồ sơ khách hàng";
        if ("APPROVE_KYC".equalsIgnoreCase(action)) return "Duyệt eKYC";
        if ("REJECT_KYC".equalsIgnoreCase(action)) return "Từ chối eKYC";
        if ("UPDATE_RATES".equalsIgnoreCase(action)) return "Cập nhật lãi suất";
        return action == null ? "Hoạt động" : action;
    }

    private void addDetail(LinearLayout parent, String value) {
        TextView text = new TextView(this);
        text.setText(value == null || value.trim().isEmpty() ? "—" : value);
        text.setTextColor(ContextCompat.getColor(this, R.color.tdt_text_secondary));
        text.setTextSize(12);
        text.setPadding(0, dp(3), 0, 0);
        parent.addView(text);
    }

    private void addAuditMessage(String value) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextColor(ContextCompat.getColor(this, R.color.tdt_text_secondary));
        text.setTextSize(13);
        text.setGravity(Gravity.CENTER_VERTICAL);
        text.setPadding(dp(10), dp(16), dp(10), dp(16));
        auditContainer.addView(text);
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void setText(TextView view, String value) {
        if (view != null) view.setText(value == null || value.trim().isEmpty()
                ? "Chưa cập nhật" : value);
    }
}