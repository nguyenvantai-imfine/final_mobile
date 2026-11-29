package com.example.ck_mobile.ui.officer;

import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.example.ck_mobile.R;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;

/** Read-only entry point for the existing Officer eKYC review mock screen. */
public class OfficerEkycReviewActivity extends BaseSecureActivity {
    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_OFFICER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_customer_transactions_ekyc);
        OfficerNavigation.bind(this);

        View approve = findViewById(R.id.btn_approve_application);
        View reject = findViewById(R.id.btn_reject_application);
        View.OnClickListener backendRequired = v ->
                Toast.makeText(this,
                        "Chưa thể phê duyệt/từ chối eKYC khi chưa có API backend và audit log.",
                        Toast.LENGTH_LONG).show();
        if (approve != null) approve.setOnClickListener(backendRequired);
        if (reject != null) reject.setOnClickListener(backendRequired);
    }
}
