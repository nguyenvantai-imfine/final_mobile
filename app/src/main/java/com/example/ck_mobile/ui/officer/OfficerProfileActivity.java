package com.example.ck_mobile.ui.officer;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.Nullable;

import com.example.ck_mobile.R;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.google.firebase.auth.FirebaseUser;

public class OfficerProfileActivity extends BaseSecureActivity {
    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_OFFICER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_audit_log_profile);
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
}
