package com.example.ck_mobile.ui.officer;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.example.ck_mobile.R;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;

/**
 * T33: Officer hỗ trợ đăng ký sinh trắc học cho KH
 * - Chụp ảnh khuôn mặt
 * - Upload Firebase Storage
 * - Lưu hồ sơ KYC vào Firestore
 * 
 * Demo-only: không thực sự kết nối backend eKYC
 */
public class OfficerEkycRegistrationActivity extends BaseSecureActivity {

    public static final String EXTRA_CUSTOMER_UID = "officer_ekyc_customer_uid";
    public static final String EXTRA_CUSTOMER_NAME = "officer_ekyc_customer_name";

    private FirebaseFirestore db;
    private FirebaseAuth auth;
    private String customerUid;
    private String customerName;

    private EditText etCccdNumber;
    private EditText etFullName;
    private TextView tvCaptureStatus;
    private Button btnCaptureFace;
    private Button btnSubmit;

    private boolean faceCaptured = false;

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_OFFICER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_officer_ekyc_registration);

        db = FirebaseFirestore.getInstance();
        auth = FirebaseAuth.getInstance();

        customerUid = getIntent().getStringExtra(EXTRA_CUSTOMER_UID);
        customerName = getIntent().getStringExtra(EXTRA_CUSTOMER_NAME);

        initViews();
        loadCustomerInfo();
    }

    private void initViews() {
        etCccdNumber = findViewById(R.id.et_cccd_number);
        etFullName = findViewById(R.id.et_full_name);
        tvCaptureStatus = findViewById(R.id.tv_capture_status);
        btnCaptureFace = findViewById(R.id.btn_capture_face);
        btnSubmit = findViewById(R.id.btn_submit);

        if (tvCaptureStatus != null) {
            tvCaptureStatus.setText("Chưa chụp ảnh khuôn mặt");
            tvCaptureStatus.setVisibility(View.VISIBLE);
        }

        if (btnCaptureFace != null) {
            btnCaptureFace.setOnClickListener(v -> captureFace());
        }

        if (btnSubmit != null) {
            btnSubmit.setOnClickListener(v -> submitEkyc());
            btnSubmit.setEnabled(false);
        }

        // Back button
        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
    }

    private void loadCustomerInfo() {
        if (customerName != null && etFullName != null) {
            etFullName.setText(customerName);
            etFullName.setEnabled(false);
        }

        if (customerUid != null) {
            db.collection("users").document(customerUid)
                    .get()
                    .addOnSuccessListener(this, doc -> {
                        if (doc.exists()) {
                            String cccd = doc.getString("cccdNumber");
                            String name = doc.getString("fullName");
                            if (cccd != null && etCccdNumber != null) {
                                etCccdNumber.setText(cccd);
                                etCccdNumber.setEnabled(false);
                            }
                            if (name != null && etFullName != null && customerName == null) {
                                etFullName.setText(name);
                                etFullName.setEnabled(false);
                            }
                        }
                    });
        }
    }

    private void captureFace() {
        // Launch face capture activity
        Intent intent = new Intent(this, com.example.ck_mobile.ui.customer.CustomerEkycFaceActivity.class);
        startActivityForResult(intent, 1001);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 1001 && resultCode == RESULT_OK) {
            faceCaptured = true;
            if (tvCaptureStatus != null) {
                tvCaptureStatus.setText("Đã chụp ảnh khuôn mặt ✓");
            }
            if (btnSubmit != null) {
                btnSubmit.setEnabled(true);
            }
        }
    }

    private void submitEkyc() {
        String cccd = etCccdNumber != null ? etCccdNumber.getText().toString().trim() : "";
        String fullName = etFullName != null ? etFullName.getText().toString().trim() : "";

        if (cccd.isEmpty()) {
            Toast.makeText(this, "Vui lòng nhập số CCCD", Toast.LENGTH_SHORT).show();
            return;
        }
        if (fullName.isEmpty()) {
            Toast.makeText(this, "Vui lòng nhập họ tên", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!faceCaptured) {
            Toast.makeText(this, "Vui lòng chụp ảnh khuôn mặt", Toast.LENGTH_SHORT).show();
            return;
        }

        FirebaseUser officer = auth.getCurrentUser();
        if (officer == null) {
            Toast.makeText(this, "Phiên đăng nhập hết hạn", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        // Create KYC record in Firestore
        Map<String, Object> kycData = new HashMap<>();
        kycData.put("customerUid", customerUid);
        kycData.put("cccdNumber", cccd);
        kycData.put("fullName", fullName);
        kycData.put("officerUid", officer.getUid());
        kycData.put("status", "PENDING");
        kycData.put("livenessPassed", true);
        kycData.put("faceImageUrl", "demo_face_image_url");
        kycData.put("createdAt", com.google.firebase.firestore.FieldValue.serverTimestamp());

        db.collection("kyc_records")
                .add(kycData)
                .addOnSuccessListener(this, docRef -> {
                    Toast.makeText(this, "Đã lưu hồ sơ eKYC thành công", Toast.LENGTH_SHORT).show();
                    finish();
                })
                .addOnFailureListener(this, e -> {
                    Toast.makeText(this, "Lỗi lưu hồ sơ: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
    }
}
