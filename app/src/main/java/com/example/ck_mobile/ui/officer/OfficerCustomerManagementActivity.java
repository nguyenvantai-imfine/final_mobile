package com.example.ck_mobile.ui.officer;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.Nullable;

import com.example.ck_mobile.R;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;

public class OfficerCustomerManagementActivity extends BaseSecureActivity {
    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_OFFICER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_customer_management);
        OfficerNavigation.bind(this);

        View notifications = findViewById(R.id.btn_notifications);
        if (notifications != null) notifications.setOnClickListener(v ->
                AuthSessionHelper.showDevelopingToast(this));
        View scan = findViewById(R.id.btn_scan_cccd);
        if (scan != null) scan.setOnClickListener(v ->
                AuthSessionHelper.showDevelopingToast(this));
    }
}
