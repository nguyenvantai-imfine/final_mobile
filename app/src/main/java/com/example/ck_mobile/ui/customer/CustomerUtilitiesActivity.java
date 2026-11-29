package com.example.ck_mobile.ui.customer;

import android.os.Bundle;
import android.view.View;
import android.widget.EditText;

import androidx.annotation.Nullable;

import com.example.ck_mobile.R;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;

public class CustomerUtilitiesActivity extends BaseSecureActivity {
    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_CUSTOMER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_utilities_hub);
        CustomerNavigation.bind(this);

        View clearSearch = findViewById(R.id.btn_clear_search);
        EditText search = findViewById(R.id.utility_search);
        if (clearSearch != null && search != null) {
            clearSearch.setOnClickListener(v -> search.setText(""));
        }
    }
}
