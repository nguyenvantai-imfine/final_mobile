package com.example.ck_mobile.ui.officer;

import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.ck_mobile.R;
import com.example.ck_mobile.repository.BankDataRepository;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.google.android.material.card.MaterialCardView;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;

import java.text.NumberFormat;
import java.util.Locale;

public class OfficerMainActivity extends BaseSecureActivity {

    private TextView tvSessionTimer;
    private TextView tvTicketTimer;
    private TextView tvTicketNumber;
    private TextView tvOfficerName;
    private TextView tvOfficerEmail;
    private TextView tvOfficerBranch;
    private TextView tvCustomerCount;
    private TextView tvPendingKycCount;
    private TextView tvAccountCount;
    private TextView tvInterestRate;
    private TextView tvWorkShift;
    private TextView tvPendingQueueCount;
    private TextView tvQuickEkycCount;
    private TextView tvInterestTerm;
    private LinearLayout kycQueueContainer;

    private BankDataRepository repository;

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_OFFICER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_officer_dashboard);

        repository = new BankDataRepository();
        tvSessionTimer = findViewById(R.id.tv_session_timer);
        tvTicketTimer = findViewById(R.id.tv_ticket_timer);
        tvTicketNumber = findViewById(R.id.tv_ticket_number);
        tvOfficerName = findViewById(R.id.tv_officer_dashboard_name);
        tvOfficerEmail = findViewById(R.id.tv_officer_dashboard_email);
        tvOfficerBranch = findViewById(R.id.tv_officer_dashboard_branch);
        tvCustomerCount = findViewById(R.id.tv_kpi_customer_count);
        tvPendingKycCount = findViewById(R.id.tv_kpi_pending_count);
        tvAccountCount = findViewById(R.id.tv_kpi_accounts_count);
        tvInterestRate = findViewById(R.id.tv_kpi_interest_rate);
        tvWorkShift = findViewById(R.id.tv_officer_work_shift);
        tvPendingQueueCount = findViewById(R.id.tv_officer_pending_queue_count);
        tvQuickEkycCount = findViewById(R.id.tv_officer_quick_ekyc_count);
        tvInterestTerm = findViewById(R.id.tv_kpi_interest_term);
        kycQueueContainer = findViewById(R.id.officer_kyc_queue_container);

        // These indicators are not stored in the current Firestore schema; do not show fabricated timers.
        setText(tvOfficerName, "Đang tải hồ sơ...");
        setText(tvOfficerEmail, "Đang tải...");
        setText(tvOfficerBranch, "Chưa có thông tin chi nhánh trong Firestore");
        setText(tvCustomerCount, "Đang tải...");
        setText(tvPendingKycCount, "Đang tải...");
        setText(tvAccountCount, "Đang tải...");
        setText(tvInterestRate, "Đang tải...");
        setText(tvSessionTimer, "Chưa có dữ liệu phiên");
        setText(tvTicketTimer, "Chưa có dữ liệu hàng chờ");
        setText(tvTicketNumber, "—");
        setText(tvWorkShift, "Ca làm chưa được lưu trên Firestore");
        setText(tvPendingQueueCount, "0");
        setText(tvQuickEkycCount, "0");
        setText(tvInterestTerm, "Kỳ hạn chưa cập nhật");
        if (kycQueueContainer != null) kycQueueContainer.removeAllViews();

        OfficerNavigation.bind(this);
        bindOfficerActions();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (repository != null) {
            loadOfficerProfile();
            loadDashboardData();
        }
    }

    private void loadOfficerProfile() {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) return;
        repository.getProfile(user.getUid(), new BankDataRepository.ProfileCallback() {
            @Override
            public void onSuccess(DocumentSnapshot profile, DocumentSnapshot kyc) {
                if (isFinishing() || isDestroyed()) return;
                setText(tvOfficerName, profile.getString("fullName"));
                String email = profile.getString("email");
                setText(tvOfficerEmail, email == null ? user.getEmail() : "Tài khoản: " + email);
                String address = profile.getString("address");
                setText(tvOfficerBranch, address == null
                        ? "Chi nhánh: Chưa cập nhật" : "Địa điểm hồ sơ: " + address);
            }

            @Override
            public void onError(String message) {
                if (!isFinishing() && !isDestroyed()) {
                    Toast.makeText(OfficerMainActivity.this, message, Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    private void loadDashboardData() {
        repository.getOfficerDashboard(new BankDataRepository.DashboardCallback() {
            @Override
            public void onSuccess(BankDataRepository.OfficerDashboardData data) {
                if (isFinishing() || isDestroyed()) return;
                setText(tvCustomerCount, String.valueOf(data.customerCount));
                setText(tvPendingKycCount, String.valueOf(data.pendingKycCount));
                setText(tvPendingQueueCount, String.valueOf(data.pendingKycCount));
                setText(tvQuickEkycCount, String.valueOf(data.pendingKycCount));
                setText(tvInterestTerm, data.highestTermMonths == 0
                        ? "Kỳ hạn chưa cập nhật" : "Kỳ hạn " + data.highestTermMonths + " tháng");
                setText(tvAccountCount, String.valueOf(data.newAccountsThisMonth));
                if (tvInterestRate != null) {
                    tvInterestRate.setText(data.highestTermMonths == 0 ? "—"
                            : String.format(Locale.US, "%.2f%%", data.highestTermRate));
                }
                renderPendingKyc(data.pendingCustomers, data.pendingKycCount);
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                setText(tvCustomerCount, "—");
                setText(tvPendingKycCount, "—");
                setText(tvAccountCount, "—");
                setText(tvInterestRate, "—");
                setText(tvPendingQueueCount, "—");
                setText(tvQuickEkycCount, "—");
                setText(tvInterestTerm, "Không tải được dữ liệu");
                if (kycQueueContainer != null) {
                    kycQueueContainer.removeAllViews();
                    addQueueMessage("Không thể tải hàng chờ eKYC: " + message);
                }
                Toast.makeText(OfficerMainActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void renderPendingKyc(java.util.List<BankDataRepository.CustomerRecord> customers, int total) {
        if (kycQueueContainer == null) return;
        kycQueueContainer.removeAllViews();
        if (customers == null || customers.isEmpty()) {
            addQueueMessage("Không có hồ sơ eKYC đang chờ duyệt.");
            return;
        }
        for (BankDataRepository.CustomerRecord customer : customers) {
            MaterialCardView card = new MaterialCardView(this);
            LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            cardParams.bottomMargin = dp(8);
            card.setLayoutParams(cardParams);
            card.setRadius(dp(12));
            card.setCardElevation(dp(2));
            card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.tdt_surface_container_lowest));

            TextView detail = new TextView(this);
            detail.setText(customer.fullName + "\n" + customer.phone + " • " + customer.kycStatus);
            detail.setTextColor(ContextCompat.getColor(this, R.color.tdt_text_primary));
            detail.setTextSize(14);
            detail.setPadding(dp(14), dp(12), dp(14), dp(12));
            card.addView(detail);
            card.setOnClickListener(v -> {
                android.content.Intent intent = new android.content.Intent(this, OfficerEkycReviewActivity.class);
                intent.putExtra(OfficerEkycReviewActivity.EXTRA_CUSTOMER_UID, customer.uid);
                startActivity(intent);
            });
            kycQueueContainer.addView(card);
        }
        if (total > customers.size()) {
            addQueueMessage("Còn " + (total - customers.size()) + " hồ sơ đang chờ trong danh sách.");
        }
    }

    private void addQueueMessage(String value) {
        TextView message = new TextView(this);
        message.setText(value);
        message.setTextSize(13);
        message.setTextColor(ContextCompat.getColor(this, R.color.tdt_text_secondary));
        message.setGravity(Gravity.CENTER_VERTICAL);
        message.setPadding(dp(12), dp(14), dp(12), dp(14));
        kycQueueContainer.addView(message);
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void setText(TextView view, String value) {
        if (view != null) view.setText(value == null || value.trim().isEmpty()
                ? "Chưa cập nhật" : value);
    }

    private void bindOfficerActions() {
        View btnLogout = findViewById(R.id.btn_officer_logout_switch);
        if (btnLogout != null) {
            btnLogout.setOnClickListener(v -> {
                String email = auth != null && auth.getCurrentUser() != null
                        ? auth.getCurrentUser().getEmail() : null;
                showLogoutConfirmDialog(email);
            });
        }

        View btnReviewEkyc = findViewById(R.id.btn_officer_review_ekyc);
        View btnViewAllEkyc = findViewById(R.id.btn_view_all_ekyc);
        View btnKpiEkyc = findViewById(R.id.card_kpi_ekyc);
        View.OnClickListener openEkyc = v ->
                startActivity(new android.content.Intent(this, OfficerEkycReviewActivity.class));
        if (btnReviewEkyc != null) btnReviewEkyc.setOnClickListener(openEkyc);
        if (btnViewAllEkyc != null) btnViewAllEkyc.setOnClickListener(openEkyc);
        if (btnKpiEkyc != null) btnKpiEkyc.setOnClickListener(openEkyc);

        View btnSavingRequests = findViewById(R.id.btn_officer_saving_requests);
        if (btnSavingRequests != null) {
            btnSavingRequests.setOnClickListener(v -> startActivity(
                    new android.content.Intent(this, OfficerSavingRequestsActivity.class)));
        }

        View btnRates = findViewById(R.id.btn_officer_interest_rates);
        if (btnRates != null) {
            btnRates.setOnClickListener(v ->
                    startActivity(new android.content.Intent(this, OfficerInterestRateActivity.class)));
        }

        View btnBiometricRegistration = findViewById(R.id.btn_officer_biometric_reg);
        if (btnBiometricRegistration != null) {
            btnBiometricRegistration.setOnClickListener(v ->
                    startActivity(new android.content.Intent(this, OfficerCustomerManagementActivity.class)));
        }

        int[] developingIds = {
                R.id.btn_officer_notifications,
                R.id.card_kpi_customers,
                R.id.card_kpi_deposit,
                R.id.card_kpi_new_accounts,
                R.id.btn_officer_open_account,
                R.id.btn_approve_ekyc_1,
                R.id.btn_check_ekyc_2,
                R.id.btn_verify_ekyc_3,
                R.id.layout_shift_support
        };
        View.OnClickListener devListener = v -> AuthSessionHelper.showDevelopingToast(this);
        for (int id : developingIds) {
            View target = findViewById(id);
            if (target != null) target.setOnClickListener(devListener);
        }
    }
}