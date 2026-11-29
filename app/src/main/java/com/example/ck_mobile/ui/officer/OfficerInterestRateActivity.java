package com.example.ck_mobile.ui.officer;

import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.example.ck_mobile.R;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;

public class OfficerInterestRateActivity extends BaseSecureActivity {
    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_OFFICER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_interest_rate_management);
        OfficerNavigation.bind(this);

        View notifications = findViewById(R.id.btn_notifications);
        if (notifications != null) notifications.setOnClickListener(v ->
                AuthSessionHelper.showDevelopingToast(this));
        View submit = findViewById(R.id.btn_submit_rate);
        if (submit != null) submit.setOnClickListener(v ->
                Toast.makeText(this,
                        "Cập nhật lãi suất cần dịch vụ backend được phân quyền.",
                        Toast.LENGTH_LONG).show());
    }
}
