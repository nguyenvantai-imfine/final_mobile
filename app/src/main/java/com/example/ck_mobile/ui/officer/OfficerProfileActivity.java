package com.example.ck_mobile.ui.officer;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.example.ck_mobile.R;
import com.example.ck_mobile.repository.BankDataRepository;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;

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

        setText(tvKpi1, "—");
        setText(tvKpi2, "—");
        setText(tvKpi3, "—");
        loadProfile();
        OfficerNavigation.bind(this);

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

    @Override
    protected void onResume() {
        super.onResume();
        if (repository != null) loadProfile();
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
            }

            @Override
            public void onError(String message) {
                if (!isFinishing() && !isDestroyed()) {
                    Toast.makeText(OfficerProfileActivity.this, message, Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    private void setText(TextView view, String value) {
        if (view != null) view.setText(value == null || value.trim().isEmpty()
                ? "Chưa cập nhật" : value);
    }
}