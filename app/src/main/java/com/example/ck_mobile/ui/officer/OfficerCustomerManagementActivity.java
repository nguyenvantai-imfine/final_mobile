package com.example.ck_mobile.ui.officer;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.ck_mobile.R;
import com.example.ck_mobile.repository.BankDataRepository;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class OfficerCustomerManagementActivity extends BaseSecureActivity {
    private BankDataRepository repository;
    private LinearLayout resultsContainer;
    private TextView tvTotalCount;
    private TextView tvFilterAllCount;
    private TextView tvFilterActiveCount;
    private TextView tvFilterLockedCount;
    private TextView tvFilterPendingCount;
    private EditText searchInput;
    private final List<BankDataRepository.CustomerRecord> allCustomers = new ArrayList<>();

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_OFFICER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_customer_management);

        repository = new BankDataRepository();
        resultsContainer = findViewById(R.id.customer_results_container);
        tvTotalCount = findViewById(R.id.tv_customer_count_total);
        tvFilterAllCount = findViewById(R.id.tv_customer_filter_all_count);
        tvFilterActiveCount = findViewById(R.id.tv_customer_filter_active_count);
        tvFilterLockedCount = findViewById(R.id.tv_customer_filter_locked_count);
        tvFilterPendingCount = findViewById(R.id.tv_customer_filter_pending_count);
        searchInput = findViewById(R.id.search_input);
        if (resultsContainer != null) resultsContainer.removeAllViews();
        if (tvTotalCount != null) tvTotalCount.setText("Đang tải...");

        OfficerNavigation.bind(this);
        if (searchInput != null) {
            searchInput.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    renderCustomers(s == null ? "" : s.toString());
                }
                @Override public void afterTextChanged(Editable s) {}
            });
        }

        View notifications = findViewById(R.id.btn_notifications);
        if (notifications != null) notifications.setOnClickListener(v ->
                AuthSessionHelper.showDevelopingToast(this));
        View scan = findViewById(R.id.btn_scan_cccd);
        if (scan != null) scan.setOnClickListener(v ->
                AuthSessionHelper.showDevelopingToast(this));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (repository != null) loadCustomers();
    }

    private void loadCustomers() {
        repository.getCustomers(new BankDataRepository.CustomersCallback() {
            @Override
            public void onSuccess(List<BankDataRepository.CustomerRecord> customers) {
                if (isFinishing() || isDestroyed()) return;
                allCustomers.clear();
                if (customers != null) allCustomers.addAll(customers);
                if (tvTotalCount != null) tvTotalCount.setText(String.valueOf(allCustomers.size()));
                int active = 0;
                int locked = 0;
                int pending = 0;
                for (BankDataRepository.CustomerRecord customer : allCustomers) {
                    if ("ACTIVE".equalsIgnoreCase(customer.status)) active++;
                    if ("LOCKED".equalsIgnoreCase(customer.status)) locked++;
                    if ("PENDING".equalsIgnoreCase(customer.kycStatus)) pending++;
                }
                setCount(tvFilterAllCount, allCustomers.size());
                setCount(tvFilterActiveCount, active);
                setCount(tvFilterLockedCount, locked);
                setCount(tvFilterPendingCount, pending);
                String query = searchInput == null ? "" : searchInput.getText().toString();
                renderCustomers(query);
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                if (resultsContainer != null) {
                    resultsContainer.removeAllViews();
                    addMessage("Không thể tải danh sách khách hàng: " + message);
                }
                if (tvTotalCount != null) tvTotalCount.setText("—");
                Toast.makeText(OfficerCustomerManagementActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void renderCustomers(String rawQuery) {
        if (resultsContainer == null) return;
        resultsContainer.removeAllViews();
        String query = rawQuery == null ? "" : rawQuery.trim().toLowerCase(Locale.ROOT);
        int visible = 0;
        for (BankDataRepository.CustomerRecord customer : allCustomers) {
            String searchable = (customer.fullName + " " + customer.phone + " "
                    + customer.email + " " + customer.accountNumber).toLowerCase(Locale.ROOT);
            if (!query.isEmpty() && !searchable.contains(query)) continue;
            resultsContainer.addView(createCustomerCard(customer));
            visible++;
        }
        if (visible == 0) {
            addMessage(allCustomers.isEmpty()
                    ? "Firestore chưa có khách hàng nào."
                    : "Không tìm thấy khách hàng phù hợp.");
        }
    }

    private View createCustomerCard(BankDataRepository.CustomerRecord customer) {
        MaterialCardView card = new MaterialCardView(this);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(10);
        card.setLayoutParams(params);
        card.setRadius(dp(12));
        card.setCardElevation(dp(2));
        card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.tdt_surface_container_lowest));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(14), dp(12), dp(14), dp(12));

        TextView name = new TextView(this);
        name.setText(customer.fullName);
        name.setTextColor(ContextCompat.getColor(this, R.color.tdt_text_primary));
        name.setTextSize(16);
        name.setTypeface(null, android.graphics.Typeface.BOLD);
        content.addView(name);

        addDetail(content, "Điện thoại: " + customer.phone);
        if (!customer.email.isEmpty()) addDetail(content, "Email: " + customer.email);
        addDetail(content, "Tài khoản thanh toán: " + customer.accountNumber);
        addDetail(content, "Tổng số tài khoản: " + customer.accountCount);
        addDetail(content, "Trạng thái: " + statusLabel(customer.status));
        addDetail(content, "eKYC: " + statusLabel(customer.kycStatus));

        MaterialButton registerEkyc = new MaterialButton(this);
        registerEkyc.setText("Hỗ trợ đăng ký eKYC");
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        actionParams.topMargin = dp(10);
        content.addView(registerEkyc, actionParams);
        registerEkyc.setOnClickListener(v -> {
            Intent intent = new Intent(this, OfficerEkycRegistrationActivity.class);
            intent.putExtra(OfficerEkycRegistrationActivity.EXTRA_CUSTOMER_UID, customer.uid);
            intent.putExtra(OfficerEkycRegistrationActivity.EXTRA_CUSTOMER_NAME, customer.fullName);
            startActivity(intent);
        });

        card.addView(content);
        return card;
    }

    private void addDetail(LinearLayout parent, String value) {
        TextView detail = new TextView(this);
        detail.setText(value);
        detail.setTextColor(ContextCompat.getColor(this, R.color.tdt_text_secondary));
        detail.setTextSize(12);
        detail.setPadding(0, dp(4), 0, 0);
        parent.addView(detail);
    }

    private void addMessage(String value) {
        if (resultsContainer == null) return;
        TextView message = new TextView(this);
        message.setText(value);
        message.setTextColor(ContextCompat.getColor(this, R.color.tdt_text_secondary));
        message.setTextSize(13);
        message.setPadding(dp(12), dp(18), dp(12), dp(18));
        resultsContainer.addView(message);
    }

    private void setCount(TextView view, int count) {
        if (view != null) view.setText(String.valueOf(count));
    }

    private String statusLabel(String status) {
        if ("ACTIVE".equalsIgnoreCase(status)) return "Đang hoạt động";
        if ("LOCKED".equalsIgnoreCase(status)) return "Đã khóa";
        if ("APPROVED".equalsIgnoreCase(status)) return "Đã duyệt";
        if ("PENDING".equalsIgnoreCase(status)) return "Đang chờ duyệt";
        if ("REJECTED".equalsIgnoreCase(status)) return "Từ chối";
        if ("NONE".equalsIgnoreCase(status)) return "Chưa có hồ sơ";
        return status == null ? "Chưa cập nhật" : status;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}