package com.example.ck_mobile.ui.customer;

import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.example.ck_mobile.R;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.google.firebase.auth.FirebaseUser;

public class CustomerProfileActivity extends BaseSecureActivity {
    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_CUSTOMER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_customer_profile);
        CustomerNavigation.bind(this);

        View logout = findViewById(R.id.btn_logout);
        if (logout != null) {
            logout.setOnClickListener(v -> {
                FirebaseUser user = auth.getCurrentUser();
                showLogoutConfirmDialog(user != null ? user.getEmail() : null);
            });
        }

        View notifications = findViewById(R.id.btn_notifications);
        if (notifications != null) {
            notifications.setOnClickListener(v ->
                    Toast.makeText(this, "Thông báo sẽ được bổ sung sau.", Toast.LENGTH_SHORT).show());
        }

        View camera = findViewById(R.id.btn_camera);
        if (camera != null) {
            camera.setOnClickListener(v -> AuthSessionHelper.showDevelopingToast(this));
        }
    }
}
