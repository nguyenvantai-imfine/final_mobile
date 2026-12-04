package com.example.ck_mobile.ui.officer;

import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.app.AlertDialog;
import android.text.InputType;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.ck_mobile.R;
import com.example.ck_mobile.repository.BankDataRepository;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.functions.FirebaseFunctions;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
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
    private View chipFilterAll;
    private View chipFilterActive;
    private View chipFilterLocked;
    private View chipFilterPending;

    private static final int FILTER_ALL = 0;
    private static final int FILTER_ACTIVE = 1;
    private static final int FILTER_LOCKED = 2;
    private static final int FILTER_PENDING = 3;
    private int currentFilterMode = FILTER_ALL;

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
        chipFilterAll = findViewById(R.id.chip_filter_all);
        chipFilterActive = findViewById(R.id.chip_filter_active);
        chipFilterLocked = findViewById(R.id.chip_filter_locked);
        chipFilterPending = findViewById(R.id.chip_filter_pending);

        if (chipFilterAll != null) chipFilterAll.setOnClickListener(v -> selectFilter(FILTER_ALL));
        if (chipFilterActive != null) chipFilterActive.setOnClickListener(v -> selectFilter(FILTER_ACTIVE));
        if (chipFilterLocked != null) chipFilterLocked.setOnClickListener(v -> selectFilter(FILTER_LOCKED));
        if (chipFilterPending != null) chipFilterPending.setOnClickListener(v -> selectFilter(FILTER_PENDING));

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
                    addCreateCustomerButton();
                    addMessage("Không thể tải danh sách khách hàng: " + message);
                }
                if (tvTotalCount != null) tvTotalCount.setText("—");
                Toast.makeText(OfficerCustomerManagementActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void selectFilter(int mode) {
        currentFilterMode = mode;
        updateFilterChipStyles();
        String query = searchInput == null ? "" : searchInput.getText().toString();
        renderCustomers(query);
    }

    private void updateFilterChipStyles() {
        if (chipFilterAll != null) chipFilterAll.setBackgroundResource(currentFilterMode == FILTER_ALL ? R.drawable.bg_filter_active : R.drawable.bg_filter_inactive);
        if (chipFilterActive != null) chipFilterActive.setBackgroundResource(currentFilterMode == FILTER_ACTIVE ? R.drawable.bg_filter_active : R.drawable.bg_filter_inactive);
        if (chipFilterLocked != null) chipFilterLocked.setBackgroundResource(currentFilterMode == FILTER_LOCKED ? R.drawable.bg_filter_active : R.drawable.bg_filter_inactive);
        if (chipFilterPending != null) chipFilterPending.setBackgroundResource(currentFilterMode == FILTER_PENDING ? R.drawable.bg_filter_active : R.drawable.bg_filter_inactive);
    }

    private void addCreateCustomerButton() {
        if (resultsContainer == null) return;
        MaterialButton createButton = new MaterialButton(this);
        createButton.setText("＋  Tạo khách hàng mới");
        LinearLayout.LayoutParams createParams = new LinearLayout.LayoutParams(-1, dp(48));
        createParams.bottomMargin = dp(12);
        resultsContainer.addView(createButton, createParams);
        createButton.setOnClickListener(v -> startActivity(new Intent(this, OfficerCreateCustomerActivity.class)));
    }

    private void renderCustomers(String rawQuery) {
        if (resultsContainer == null) return;
        resultsContainer.removeAllViews();
        addCreateCustomerButton();
        String query = rawQuery == null ? "" : rawQuery.trim().toLowerCase(Locale.ROOT);
        int visible = 0;
        for (BankDataRepository.CustomerRecord customer : allCustomers) {
            String searchable = (customer.fullName + " " + customer.phone + " "
                    + customer.email + " " + customer.accountNumber).toLowerCase(Locale.ROOT);
            if (!query.isEmpty() && !searchable.contains(query)) continue;

            // Apply filter mode
            if (currentFilterMode == FILTER_ACTIVE && !"ACTIVE".equalsIgnoreCase(customer.status)) continue;
            if (currentFilterMode == FILTER_LOCKED && !"LOCKED".equalsIgnoreCase(customer.status)) continue;
            if (currentFilterMode == FILTER_PENDING && !"PENDING".equalsIgnoreCase(customer.kycStatus) && !"PENDING_REVIEW".equalsIgnoreCase(customer.kycStatus)) continue;

            resultsContainer.addView(createCustomerCard(customer));
            visible++;
        }
        if (visible == 0) {
            addMessage(allCustomers.isEmpty()
                    ? "Firestore chưa có khách hàng nào."
                    : "Không tìm thấy khách hàng phù hợp với bộ lọc.");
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
        name.setTypeface(null, Typeface.BOLD);
        content.addView(name);

        addDetail(content, "Điện thoại: " + customer.phone);
        if (!customer.email.isEmpty()) addDetail(content, "Email: " + customer.email);
        addDetail(content, "Tài khoản thanh toán: " + customer.accountNumber);
        addDetail(content, "Tổng số tài khoản: " + customer.accountCount);
        addDetail(content, "Trạng thái: " + statusLabel(customer.status));
        addDetail(content, "eKYC: " + statusLabel(customer.kycStatus));

        MaterialButton registerEkyc = new MaterialButton(this);
        registerEkyc.setText("Hướng dẫn khách hàng gửi Face Liveness");
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        actionParams.topMargin = dp(10);
        content.addView(registerEkyc, actionParams);
        registerEkyc.setOnClickListener(v -> {
            boolean pending = "PENDING".equalsIgnoreCase(customer.kycStatus);
            AlertDialog.Builder guide = new AlertDialog.Builder(this)
                    .setTitle("Quy trình xác thực khuôn mặt")
                    .setMessage(
                            "Khách hàng cần tự đăng nhập vào tài khoản của mình, mở Trang chủ TDT Bank, " +
                            "chạm vào trạng thái eKYC và đồng ý xử lý dữ liệu khuôn mặt. Ứng dụng sẽ ghi " +
                            "video selfie và chụp ảnh, sau đó gửi video đến Face Liveness API. " +
                            "Bank Officer chỉ xem bằng chứng và xét duyệt; không chụp ảnh thay khách hàng."
                    )
                    .setNegativeButton("Đóng", null);
            if (pending) {
                guide.setPositiveButton("Mở hồ sơ chờ duyệt", (dialog, which) -> {
                    Intent intent = new Intent(this, OfficerEkycReviewActivity.class);
                    intent.putExtra(OfficerEkycReviewActivity.EXTRA_CUSTOMER_UID, customer.uid);
                    startActivity(intent);
                });
            }
            guide.show();
        });

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        MaterialButton edit = new MaterialButton(this);
        edit.setText("Sửa");
        MaterialButton lock = new MaterialButton(this);
        lock.setText("LOCKED".equalsIgnoreCase(customer.status) ? "Mở khóa" : "Khóa");
        LinearLayout.LayoutParams action = new LinearLayout.LayoutParams(0, dp(44), 1);
        action.setMargins(dp(3), dp(8), dp(3), 0);
        actions.addView(edit, action);
        actions.addView(lock, action);
        content.addView(actions);
        edit.setOnClickListener(v -> showEditDialog(customer));
        lock.setOnClickListener(v -> showStatusDialog(customer));
        card.addView(content);
        return card;
    }


    private void showEditDialog(BankDataRepository.CustomerRecord customer) {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), 0);
        EditText name = dialogField(form, "Họ và tên", customer.fullName, InputType.TYPE_CLASS_TEXT);
        EditText email = dialogField(form, "Email (không thể thay đổi tại màn hình này)", customer.email, InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        email.setEnabled(false);
        EditText phone = dialogField(form, "Số điện thoại", customer.phone, InputType.TYPE_CLASS_PHONE);
        EditText address = dialogField(form, "Địa chỉ", customer.address, InputType.TYPE_CLASS_TEXT);
        new AlertDialog.Builder(this).setTitle("Cập nhật khách hàng").setView(form)
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Lưu", (dialog, which) -> {
                    Map<String, Object> data = new HashMap<>();
                    data.put("fullName", name.getText().toString().trim());
                    data.put("phone", phone.getText().toString().trim());
                    data.put("address", address.getText().toString().trim());
                    data.put("updatedAt", FieldValue.serverTimestamp());

                    FirebaseFirestore.getInstance().collection("users").document(customer.uid)
                            .update(data)
                            .addOnSuccessListener(result -> {
                                Toast.makeText(this, "Đã cập nhật hồ sơ khách hàng.", Toast.LENGTH_SHORT).show();
                                loadCustomers();
                            })
                            .addOnFailureListener(error ->
                                    Toast.makeText(this, "Cập nhật thất bại: " + error.getMessage(), Toast.LENGTH_LONG).show());
                }).show();
    }

    private void showStatusDialog(BankDataRepository.CustomerRecord customer) {
        boolean locking = !"LOCKED".equalsIgnoreCase(customer.status);
        EditText reason = new EditText(this);
        reason.setHint(locking ? "Lý do khóa (ít nhất 5 ký tự)" : "Lý do mở khóa (ít nhất 5 ký tự)");
        reason.setMinLines(2);
        new AlertDialog.Builder(this)
                .setTitle(locking ? "Khóa khách hàng?" : "Mở khóa khách hàng?")
                .setMessage(locking ? "Khách hàng sẽ không thể đăng nhập cho đến khi được mở khóa." : "Khôi phục quyền đăng nhập cho khách hàng.")
                .setView(reason)
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Xác nhận", (dialog, which) -> {
                    String note = reason.getText().toString().trim();
                    if (note.length() < 5) {
                        Toast.makeText(this, "Vui lòng nhập lý do tối thiểu 5 ký tự.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    Map<String, Object> data = new HashMap<>();
                    data.put("status", locking ? "LOCKED" : "ACTIVE");
                    data.put("statusReason", note);
                    data.put("statusChangedAt", FieldValue.serverTimestamp());
                    data.put("updatedAt", FieldValue.serverTimestamp());

                    FirebaseFirestore.getInstance().collection("users").document(customer.uid)
                            .update(data)
                            .addOnSuccessListener(result -> {
                                Toast.makeText(this, locking ? "Đã khóa khách hàng." : "Đã mở khóa khách hàng.", Toast.LENGTH_SHORT).show();
                                loadCustomers();
                            })
                            .addOnFailureListener(error ->
                                    Toast.makeText(this, "Thao tác thất bại: " + error.getMessage(), Toast.LENGTH_LONG).show());
                }).show();
    }

    private EditText dialogField(LinearLayout parent, String hint, String value, int type) {
        EditText field = new EditText(this);
        field.setHint(hint);
        field.setText(value == null ? "" : value);
        field.setInputType(type);
        parent.addView(field);
        return field;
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