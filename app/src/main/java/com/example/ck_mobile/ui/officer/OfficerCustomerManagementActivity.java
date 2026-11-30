package com.example.ck_mobile.ui.officer;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.ck_mobile.R;
import com.example.ck_mobile.repository.BankDataRepository;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class OfficerCustomerManagementActivity extends BaseSecureActivity {
    private BankDataRepository repository;
    private RecyclerView resultsRecyclerView;
    private OfficerCustomerAdapter customerAdapter;
    private TextView tvListMessage;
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
        resultsRecyclerView = findViewById(R.id.customer_results_container);
        tvListMessage = findViewById(R.id.tv_customer_list_message);
        tvTotalCount = findViewById(R.id.tv_customer_count_total);
        tvFilterAllCount = findViewById(R.id.tv_customer_filter_all_count);
        tvFilterActiveCount = findViewById(R.id.tv_customer_filter_active_count);
        tvFilterLockedCount = findViewById(R.id.tv_customer_filter_locked_count);
        tvFilterPendingCount = findViewById(R.id.tv_customer_filter_pending_count);
        searchInput = findViewById(R.id.search_input);

        customerAdapter = new OfficerCustomerAdapter();
        if (resultsRecyclerView != null) {
            resultsRecyclerView.setLayoutManager(new LinearLayoutManager(this));
            resultsRecyclerView.setNestedScrollingEnabled(false);
            resultsRecyclerView.setAdapter(customerAdapter);
        }
        showListMessage("Đang tải danh sách khách hàng...", false);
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
        showListMessage("Đang tải danh sách khách hàng...", false);
        repository.getCustomers(new BankDataRepository.CustomersCallback() {
            @Override
            public void onSuccess(List<BankDataRepository.CustomerRecord> customers) {
                if (isFinishing() || isDestroyed()) return;
                allCustomers.clear();
                if (customers != null) allCustomers.addAll(customers);
                updateCounters();
                String query = searchInput == null ? "" : searchInput.getText().toString();
                renderCustomers(query);
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                customerAdapter.submitList(new ArrayList<>());
                showListMessage("Không thể tải danh sách khách hàng: " + message, true);
                if (tvTotalCount != null) tvTotalCount.setText("—");
                Toast.makeText(OfficerCustomerManagementActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void updateCounters() {
        int active = 0;
        int locked = 0;
        int pending = 0;
        for (BankDataRepository.CustomerRecord customer : allCustomers) {
            if ("ACTIVE".equalsIgnoreCase(customer.status)) active++;
            if ("LOCKED".equalsIgnoreCase(customer.status)) locked++;
            if ("PENDING".equalsIgnoreCase(customer.kycStatus)) pending++;
        }
        if (tvTotalCount != null) tvTotalCount.setText(String.valueOf(allCustomers.size()));
        setCount(tvFilterAllCount, allCustomers.size());
        setCount(tvFilterActiveCount, active);
        setCount(tvFilterLockedCount, locked);
        setCount(tvFilterPendingCount, pending);
    }

    private void renderCustomers(String rawQuery) {
        if (customerAdapter == null) return;
        String query = rawQuery == null ? "" : rawQuery.trim().toLowerCase(Locale.ROOT);
        List<BankDataRepository.CustomerRecord> filtered = new ArrayList<>();
        for (BankDataRepository.CustomerRecord customer : allCustomers) {
            String searchable = (safe(customer.fullName) + " " + safe(customer.phone) + " "
                    + safe(customer.email) + " " + safe(customer.accountNumber)).toLowerCase(Locale.ROOT);
            if (query.isEmpty() || searchable.contains(query)) filtered.add(customer);
        }
        customerAdapter.submitList(filtered);
        if (filtered.isEmpty()) {
            showListMessage(allCustomers.isEmpty()
                    ? "Firestore chưa có khách hàng nào."
                    : "Không tìm thấy khách hàng phù hợp.", true);
        } else {
            showListMessage("", false);
        }
    }

    private void showListMessage(String message, boolean visible) {
        if (tvListMessage == null) return;
        tvListMessage.setText(message);
        tvListMessage.setVisibility(visible || message != null && !message.isEmpty()
                ? View.VISIBLE : View.GONE);
        if (resultsRecyclerView != null) {
            resultsRecyclerView.setVisibility(visible ? View.GONE : View.VISIBLE);
        }
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }

    private void setCount(TextView view, int count) {
        if (view != null) view.setText(String.valueOf(count));
    }
}
