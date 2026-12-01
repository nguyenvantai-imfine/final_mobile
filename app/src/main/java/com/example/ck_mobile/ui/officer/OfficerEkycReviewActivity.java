package com.example.ck_mobile.ui.officer;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.example.ck_mobile.R;
import com.example.ck_mobile.repository.BankDataRepository;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class OfficerEkycReviewActivity extends BaseSecureActivity {
    public static final String EXTRA_CUSTOMER_UID = "extra_customer_uid";

    private BankDataRepository repository;
    private FirebaseFirestore db;
    private String customerUid;
    private TextView tvApplicationId;
    private TextView tvApplicant;
    private TextView tvType;
    private TextView tvStatus;
    private TextView tvFrontImage;
    private TextView tvBackImage;
    private TextView tvCccdNumber;
    private TextView tvFingerprint;
    private TextView tvLiveness;
    private TextView tvAiMatch;
    private TextView tvAiNote;
    private TextView tvOcrStatus;

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_OFFICER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_customer_transactions_ekyc);
        repository = new BankDataRepository();
        db = FirebaseFirestore.getInstance();
        customerUid = getIntent().getStringExtra(EXTRA_CUSTOMER_UID);

        tvApplicationId = findViewById(R.id.tv_ekyc_application_id);
        tvApplicant = findViewById(R.id.tv_ekyc_applicant);
        tvType = findViewById(R.id.tv_ekyc_type);
        tvStatus = findViewById(R.id.tv_ekyc_status);
        tvFrontImage = findViewById(R.id.tv_ekyc_front_image_status);
        tvBackImage = findViewById(R.id.tv_ekyc_back_image_status);
        tvCccdNumber = findViewById(R.id.tv_ekyc_cccd_number);
        tvFingerprint = findViewById(R.id.tv_ekyc_fingerprint);
        tvLiveness = findViewById(R.id.tv_ekyc_liveness);
        tvAiMatch = findViewById(R.id.tv_ekyc_ai_match);
        tvAiNote = findViewById(R.id.tv_ekyc_ai_note);
        tvOcrStatus = findViewById(R.id.tv_ekyc_ocr_status);

        View sectionTransactions = findViewById(R.id.section_tx);
        View sectionEkyc = findViewById(R.id.section_ekyc);
        if (sectionTransactions != null) sectionTransactions.setVisibility(View.GONE);
        if (sectionEkyc != null) sectionEkyc.setVisibility(View.VISIBLE);

        setText(tvApplicationId, "Đang tải hồ sơ...");
        setText(tvApplicant, "Đang tải...");
        setText(tvType, "eKYC cá nhân");
        setText(tvStatus, "Đang tải trạng thái...");
        setText(tvFrontImage, "Chưa có ảnh trong Firestore");
        setText(tvBackImage, "Chưa có ảnh trong Firestore");
        setText(tvCccdNumber, "Không có dữ liệu CCCD");
        setText(tvFingerprint, "Không có dữ liệu vân tay");
        setText(tvLiveness, "Chưa có dữ liệu kiểm tra sống");
        setText(tvAiMatch, "Chưa có kết quả AI");
        setText(tvAiNote, "Không có dữ liệu phân tích AI trong Firestore");
        setText(tvOcrStatus, "Chưa có kết quả OCR");

        OfficerNavigation.bind(this);
        View approve = findViewById(R.id.btn_approve_application);
        View reject = findViewById(R.id.btn_reject_application);
        if (approve != null) approve.setOnClickListener(v -> approveEkyc());
        if (reject != null) reject.setOnClickListener(v -> rejectEkyc());

        loadSelectedCustomer();
    }

    private void loadSelectedCustomer() {
        if (customerUid != null && !customerUid.trim().isEmpty()) {
            loadProfile(customerUid);
            return;
        }
        repository.getCustomers(new BankDataRepository.CustomersCallback() {
            @Override
            public void onSuccess(List<BankDataRepository.CustomerRecord> customers) {
                for (BankDataRepository.CustomerRecord customer : customers) {
                    if ("PENDING".equalsIgnoreCase(customer.kycStatus)) {
                        customerUid = customer.uid;
                        loadProfile(customerUid);
                        return;
                    }
                }
                setText(tvStatus, "Không có hồ sơ eKYC chờ duyệt");
                setText(tvApplicant, "Danh sách hiện không có hồ sơ đang chờ.");
            }

            @Override
            public void onError(String message) {
                Toast.makeText(OfficerEkycReviewActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void loadProfile(String uid) {
        repository.getProfile(uid, new BankDataRepository.ProfileCallback() {
            @Override
            public void onSuccess(DocumentSnapshot profile, DocumentSnapshot kyc) {
                if (isFinishing() || isDestroyed()) return;
                String name = profile.getString("fullName");
                String status = kyc != null && kyc.exists()
                        ? kyc.getString("status") : profile.getString("kycStatus");
                setText(tvApplicationId, "Mã hồ sơ: " + uid.substring(Math.max(0, uid.length() - 8)));
                setText(tvApplicant, name);
                setText(tvStatus, statusLabel(status));
                setText(tvType, "Xác thực danh tính cá nhân");
                if (kyc != null && kyc.exists()) {
                    Boolean liveness = kyc.getBoolean("livenessPassed");
                    setText(tvLiveness, liveness == null ? "Chưa có dữ liệu"
                            : liveness ? "Đã ghi nhận kiểm tra sống" : "Chưa đạt kiểm tra sống");
                    String note = kyc.getString("note");
                    setText(tvAiNote, note == null || note.trim().isEmpty()
                            ? "Không có ghi chú bổ sung trong Firestore" : note);
                    Object createdAt = kyc.get("createdAt");
                    setText(findViewById(R.id.tv_ekyc_time_ago), formatDate(createdAt));
                }
            }

            @Override
            public void onError(String message) {
                if (!isFinishing() && !isDestroyed()) {
                    setText(tvStatus, "Không thể tải hồ sơ eKYC");
                    Toast.makeText(OfficerEkycReviewActivity.this, message, Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    private String statusLabel(String status) {
        if ("PENDING".equalsIgnoreCase(status)) return "Đang chờ duyệt";
        if ("APPROVED".equalsIgnoreCase(status)) return "Đã duyệt";
        if ("REJECTED".equalsIgnoreCase(status)) return "Đã từ chối";
        return "Chưa có hồ sơ eKYC";
    }

    private String formatDate(Object value) {
        Date date = value instanceof Timestamp ? ((Timestamp) value).toDate()
                : value instanceof Date ? (Date) value : null;
        return date == null ? "Thời gian chưa cập nhật"
                : new SimpleDateFormat("dd/MM/yyyy HH:mm", new Locale("vi", "VN")).format(date);
    }

    private void setText(TextView view, String value) {
        if (view != null) view.setText(value == null || value.trim().isEmpty()
                ? "Chưa cập nhật" : value);
    }

    private void approveEkyc() {
        if (customerUid == null) {
            Toast.makeText(this, "Không có khách hàng để duyệt", Toast.LENGTH_SHORT).show();
            return;
        }
        db.collection("users")
                .document(customerUid)
                .update("kycStatus", "APPROVED")
                .addOnSuccessListener(aVoid -> {
                    Toast.makeText(this, "Đã duyệt hồ sơ eKYC", Toast.LENGTH_SHORT).show();
                    finish();
                })
                .addOnFailureListener(e -> {
                    Toast.makeText(this, "Lỗi duyệt: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
    }

    private void rejectEkyc() {
        if (customerUid == null) {
            Toast.makeText(this, "Không có khách hàng để từ chối", Toast.LENGTH_SHORT).show();
            return;
        }
        db.collection("users")
                .document(customerUid)
                .update("kycStatus", "REJECTED")
                .addOnSuccessListener(aVoid -> {
                    Toast.makeText(this, "Đã từ chối hồ sơ eKYC", Toast.LENGTH_SHORT).show();
                    finish();
                })
                .addOnFailureListener(e -> {
                    Toast.makeText(this, "Lỗi từ chối: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
    }
}
