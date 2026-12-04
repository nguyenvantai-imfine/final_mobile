package com.example.ck_mobile.ui.officer;

import android.content.Intent;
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
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.List;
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
    private TextView tvInterestTerm;
    private LinearLayout kycQueueContainer;
    private View layoutNeedsProcessing;

    private BankDataRepository repository;
    private ListenerRegistration liveDashboardKycListener;
    private ListenerRegistration liveSavingApprovedListener;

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
        tvInterestTerm = findViewById(R.id.tv_kpi_interest_term);
        kycQueueContainer = findViewById(R.id.officer_kyc_queue_container);
        layoutNeedsProcessing = findViewById(R.id.layout_kpi_needs_processing);

        setText(tvOfficerName, "Đang tải hồ sơ...");
        setText(tvOfficerEmail, "Đang tải...");
        setText(tvOfficerBranch, "Chưa có thông tin chi nhánh trong Firestore");
        setText(tvCustomerCount, "Đang tải...");
        setText(tvPendingKycCount, "0");
        setText(tvAccountCount, "Đang tải...");
        setText(tvInterestRate, "Đang tải...");
        setText(tvSessionTimer, "Chưa có dữ liệu phiên");
        setText(tvTicketTimer, "Chưa có dữ liệu hàng chờ");
        setText(tvTicketNumber, "—");
        setText(tvWorkShift, "Ca làm chưa được lưu trên Firestore");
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
        listenRealtimePendingKyc();
        listenRealtimeApprovedSavings();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (liveDashboardKycListener != null) {
            liveDashboardKycListener.remove();
            liveDashboardKycListener = null;
        }
        if (liveSavingApprovedListener != null) {
            liveSavingApprovedListener.remove();
            liveSavingApprovedListener = null;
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
                setText(tvInterestTerm, data.highestTermMonths == 0
                        ? "Kỳ hạn chưa cập nhật" : "Kỳ hạn " + data.highestTermMonths + " tháng");
                if (tvInterestRate != null) {
                    tvInterestRate.setText(data.highestTermMonths == 0 ? "—"
                            : String.format(Locale.US, "%.2f%%", data.highestTermRate));
                }
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                setText(tvCustomerCount, "—");
                setText(tvAccountCount, "—");
                setText(tvInterestRate, "—");
                setText(tvInterestTerm, "Không tải được dữ liệu");
            }
        });
    }

    private void listenRealtimePendingKyc() {
        if (liveDashboardKycListener != null) liveDashboardKycListener.remove();

        liveDashboardKycListener = FirebaseFirestore.getInstance()
                .collection("biometric_faces")
                .whereEqualTo("kycStatus", "PENDING_REVIEW")
                .addSnapshotListener((snapshot, error) -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (error != null) {
                        if (kycQueueContainer != null) {
                            kycQueueContainer.removeAllViews();
                            addQueueMessage("Không thể tải hàng chờ eKYC thời gian thực.");
                        }
                        return;
                    }

                    int count = (snapshot != null) ? snapshot.size() : 0;
                    setText(tvPendingKycCount, String.valueOf(count));

                    if (layoutNeedsProcessing != null) {
                        layoutNeedsProcessing.setVisibility(count > 0 ? View.VISIBLE : View.GONE);
                    }

                    if (snapshot == null || snapshot.isEmpty()) {
                        if (kycQueueContainer != null) {
                            kycQueueContainer.removeAllViews();
                            addQueueMessage("Không có hồ sơ eKYC nào đang chờ duyệt.");
                        }
                        return;
                    }

                    renderLivePendingKyc(snapshot.getDocuments());
                });
    }

    private void listenRealtimeApprovedSavings() {
        if (liveSavingApprovedListener != null) liveSavingApprovedListener.remove();

        liveSavingApprovedListener = FirebaseFirestore.getInstance()
                .collection("saving_requests")
                .whereEqualTo("status", "APPROVED")
                .addSnapshotListener((snapshot, error) -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (error != null || snapshot == null) return;
                    int approvedSavingsCount = snapshot.size();
                    setText(tvAccountCount, String.valueOf(approvedSavingsCount));
                });
    }

    private void renderLivePendingKyc(List<DocumentSnapshot> faceDocs) {
        if (kycQueueContainer == null) return;
        kycQueueContainer.removeAllViews();

        FirebaseFirestore db = FirebaseFirestore.getInstance();
        for (DocumentSnapshot faceDoc : faceDocs) {
            String uid = faceDoc.getId();
            MaterialCardView card = new MaterialCardView(this);
            LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            cardParams.bottomMargin = dp(8);
            card.setLayoutParams(cardParams);
            card.setRadius(dp(12));
            card.setCardElevation(dp(2));
            card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.tdt_surface_container_lowest));

            TextView detail = new TextView(this);
            detail.setText("Khách hàng UID: " + uid.substring(Math.max(0, uid.length() - 8)) + "\nTrạng thái: ĐANG CHỜ PHÊ DUYỆT");
            detail.setTextColor(ContextCompat.getColor(this, R.color.tdt_text_primary));
            detail.setTextSize(14);
            detail.setPadding(dp(14), dp(12), dp(14), dp(12));
            card.addView(detail);

            db.collection("users").document(uid).get().addOnSuccessListener(userDoc -> {
                if (userDoc != null && userDoc.exists()) {
                    String name = userDoc.getString("fullName");
                    String phone = userDoc.getString("phone");
                    String email = userDoc.getString("email");
                    String title = (name != null ? name : (email != null ? email : "Khách hàng"))
                            + "\n" + (phone != null ? phone : "Chưa có SĐT") + " • PENDING_REVIEW";
                    detail.setText(title);
                }
            });

            card.setOnClickListener(v -> {
                Intent intent = new Intent(this, OfficerEkycReviewActivity.class);
                intent.putExtra(OfficerEkycReviewActivity.EXTRA_CUSTOMER_UID, uid);
                startActivity(intent);
            });
            kycQueueContainer.addView(card);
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

        View.OnClickListener openEkyc = v ->
                startActivity(new Intent(this, OfficerEkycReviewActivity.class));

        View btnReviewEkyc = findViewById(R.id.btn_officer_review_ekyc);
        View btnViewAllEkyc = findViewById(R.id.btn_view_all_ekyc);
        View btnBiometricReg = findViewById(R.id.btn_officer_biometric_reg);
        View cardKpiEkycPending = findViewById(R.id.card_kpi_ekyc_pending);

        if (btnReviewEkyc != null) btnReviewEkyc.setOnClickListener(openEkyc);
        if (btnViewAllEkyc != null) btnViewAllEkyc.setOnClickListener(openEkyc);
        if (btnBiometricReg != null) btnBiometricReg.setOnClickListener(openEkyc);
        if (cardKpiEkycPending != null) cardKpiEkycPending.setOnClickListener(openEkyc);

        View.OnClickListener openCustomers = v ->
                startActivity(new Intent(this, OfficerCustomerManagementActivity.class));

        View cardKpiCustomers = findViewById(R.id.card_kpi_customers);
        View btnCreateCustomer = findViewById(R.id.btn_officer_create_customer);

        if (cardKpiCustomers != null) cardKpiCustomers.setOnClickListener(openCustomers);

        if (btnCreateCustomer != null) {
            btnCreateCustomer.setOnClickListener(v ->
                    startActivity(new Intent(this, OfficerCreateCustomerActivity.class)));
        }

        View.OnClickListener openSavingRequests = v ->
                startActivity(new Intent(this, OfficerSavingRequestsActivity.class));

        View cardKpiNewAccounts = findViewById(R.id.card_kpi_new_accounts);
        View btnSavingRequests = findViewById(R.id.btn_officer_saving_requests);

        if (cardKpiNewAccounts != null) cardKpiNewAccounts.setOnClickListener(openSavingRequests);
        if (btnSavingRequests != null) btnSavingRequests.setOnClickListener(openSavingRequests);

        View.OnClickListener openProfile = v ->
                startActivity(new Intent(this, OfficerProfileActivity.class));

        View btnJournal = findViewById(R.id.btn_officer_journal);
        if (btnJournal != null) btnJournal.setOnClickListener(openProfile);

        View.OnClickListener openRates = v ->
                startActivity(new Intent(this, OfficerInterestRateActivity.class));

        View cardKpiInterestRate = findViewById(R.id.card_kpi_interest_rate);
        View btnRates = findViewById(R.id.btn_officer_interest_rates);

        if (cardKpiInterestRate != null) cardKpiInterestRate.setOnClickListener(openRates);
        if (btnRates != null) btnRates.setOnClickListener(openRates);

        int[] developingIds = {
                R.id.btn_officer_notifications,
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