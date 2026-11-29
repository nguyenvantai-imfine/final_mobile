package com.example.ck_mobile.ui.customer;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.example.ck_mobile.R;
import com.example.ck_mobile.repository.BankDataRepository;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class CustomerBranchMapActivity extends BaseSecureActivity {
    private BankDataRepository repository;
    private final List<BankDataRepository.BranchRecord> branches = new ArrayList<>();
    private TextView tvStatus;
    private TextView tvBranchName;
    private TextView tvBranchAddress;
    private TextView tvBranchHours;
    private TextView tvBranchPhone;
    private EditText etSearch;

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_CUSTOMER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_branch_map);
        repository = new BankDataRepository();

        tvStatus = findViewById(R.id.tv_branch_firestore_status);
        tvBranchName = findViewById(R.id.tv_branch_detail_name);
        tvBranchAddress = findViewById(R.id.tv_branch_detail_address);
        tvBranchHours = findViewById(R.id.tv_branch_detail_hours);
        tvBranchPhone = findViewById(R.id.tv_branch_detail_phone);
        etSearch = findViewById(R.id.et_search);
        hideMockMapMarkers();
        setText(findViewById(R.id.tv_branch_distance_short), "Khoảng cách chưa được xác định");
        setText(findViewById(R.id.tv_branch_distance_long), "Chưa có dữ liệu vị trí hiện tại");
        setText(findViewById(R.id.tv_branch_open_status), "Chưa xác định trạng thái mở cửa");

        CustomerNavigation.bind(this);
        View back = findViewById(R.id.btn_back);
        if (back != null) back.setOnClickListener(v -> finish());

        View listView = findViewById(R.id.btn_list_view);
        if (listView != null) listView.setOnClickListener(v -> showBranchList());

        if (etSearch != null) {
            etSearch.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    updateBranchStatus(s == null ? "" : s.toString());
                }
                @Override public void afterTextChanged(Editable s) {}
            });
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (repository != null) loadBranches();
    }

    private void hideMockMapMarkers() {
        int[] markerIds = {
                R.id.map_marker_current_location,
                R.id.map_marker_atm_1,
                R.id.map_marker_atm_2,
                R.id.map_marker_secondary_branch,
                R.id.map_marker_selected_branch
        };
        for (int id : markerIds) {
            View marker = findViewById(id);
            if (marker != null) marker.setVisibility(View.GONE);
        }
    }

    private void loadBranches() {
        repository.getActiveBranches(new BankDataRepository.CatalogCallback<BankDataRepository.BranchRecord>() {
            @Override
            public void onSuccess(List<BankDataRepository.BranchRecord> items) {
                if (isFinishing() || isDestroyed()) return;
                branches.clear();
                if (items != null) branches.addAll(items);
                if (branches.isEmpty()) {
                    setText(tvStatus, "Firestore chưa có chi nhánh đang hoạt động.");
                    setText(tvBranchName, "Chưa có chi nhánh");
                    setText(tvBranchAddress, "Chưa cập nhật địa chỉ");
                    setText(tvBranchHours, "Chưa cập nhật giờ làm việc");
                    setText(tvBranchPhone, "Chưa cập nhật hotline");
                    return;
                }
                bindBranch(branches.get(0));
                updateBranchStatus(etSearch == null ? "" : etSearch.getText().toString());
            }

            @Override
            public void onError(String message) {
                setText(tvStatus, "Không tải được dữ liệu chi nhánh.");
                Toast.makeText(CustomerBranchMapActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void bindBranch(BankDataRepository.BranchRecord branch) {
        setText(tvBranchName, branch.name);
        setText(tvBranchAddress, branch.address);
        setText(tvBranchHours, branch.openHours);
        setText(tvBranchPhone, branch.phone);
        setText(findViewById(R.id.tv_branch_distance_short), "Khoảng cách chưa được xác định");
        setText(findViewById(R.id.tv_branch_distance_long), "Chưa có dữ liệu vị trí hiện tại");
        setText(findViewById(R.id.tv_branch_open_status), "Giờ hoạt động: " + branch.openHours);
    }

    private void updateBranchStatus(String rawQuery) {
        String query = rawQuery == null ? "" : rawQuery.trim().toLowerCase(Locale.ROOT);
        int count = 0;
        for (BankDataRepository.BranchRecord branch : branches) {
            String value = (branch.name + " " + branch.address).toLowerCase(Locale.ROOT);
            if (query.isEmpty() || value.contains(query)) count++;
        }
        if (tvStatus != null) {
            tvStatus.setText("Firestore: " + count + "/" + branches.size()
                    + " chi nhánh phù hợp. Nền bản đồ là minh họa, chưa định vị marker theo tọa độ.");
        }
    }

    private void showBranchList() {
        String query = etSearch == null ? "" : etSearch.getText().toString().trim().toLowerCase(Locale.ROOT);
        List<BankDataRepository.BranchRecord> filtered = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (BankDataRepository.BranchRecord branch : branches) {
            String value = (branch.name + " " + branch.address).toLowerCase(Locale.ROOT);
            if (!query.isEmpty() && !value.contains(query)) continue;
            filtered.add(branch);
            labels.add(branch.name + "\n" + branch.address);
        }
        if (filtered.isEmpty()) {
            Toast.makeText(this, "Không có chi nhánh phù hợp.", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] options = labels.toArray(new String[0]);
        new AlertDialog.Builder(this)
                .setTitle("Chi nhánh TDT Bank (" + filtered.size() + ")")
                .setItems(options, (dialog, which) -> bindBranch(filtered.get(which)))
                .setNegativeButton("Đóng", null)
                .show();
    }

    private void setText(TextView view, String value) {
        if (view != null) view.setText(value == null || value.trim().isEmpty()
                ? "Chưa cập nhật" : value);
    }
}