package com.example.ck_mobile.ui.customer;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.Nullable;

import com.example.ck_mobile.R;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;

public class CustomerBranchMapActivity extends BaseSecureActivity {
    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_CUSTOMER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_branch_map);
        CustomerNavigation.bind(this);

        View back = findViewById(R.id.btn_back);
        if (back != null) back.setOnClickListener(v -> finish());

        View listView = findViewById(R.id.btn_list_view);
        if (listView != null) {
            listView.setOnClickListener(v -> AuthSessionHelper.showDevelopingToast(this));
        }
    }
}
