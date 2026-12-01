package com.example.ck_mobile.ui.officer;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;

import com.example.ck_mobile.R;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.ui.customer.CustomerEkycFaceActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;

import java.io.File;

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

    private String customerUid;
    private String customerName;

    private EditText etCccdNumber;
    private EditText etFullName;
    private TextView tvCaptureStatus;
    private Button btnCaptureFace;
    private Button btnSubmit;

    private boolean customerLoaded = false;
    private boolean faceCaptured = false;
    private boolean faceChallengePassed = false;
    private File capturedFaceImage;

    private final ActivityResultLauncher<Intent> faceCaptureLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.StartActivityForResult(),
                    this::onFaceCaptureResult
            );

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_OFFICER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_officer_ekyc_registration);

        customerUid = getIntent().getStringExtra(EXTRA_CUSTOMER_UID);
        customerName = getIntent().getStringExtra(EXTRA_CUSTOMER_NAME);

        initViews();
        if (customerUid == null || customerUid.trim().isEmpty()) {
            Toast.makeText(this, "Thiếu khách hàng cần hỗ trợ eKYC.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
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
            btnCaptureFace.setEnabled(false);
            btnCaptureFace.setOnClickListener(v -> captureFace());
        }

        if (btnSubmit != null) {
            btnSubmit.setOnClickListener(v -> submitEkyc());
            btnSubmit.setText("Lưu hồ sơ eKYC (giai đoạn 2)");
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
                        if (!doc.exists()
                                || !"CUSTOMER".equalsIgnoreCase(doc.getString("role"))
                                || !"ACTIVE".equalsIgnoreCase(doc.getString("status"))) {
                            Toast.makeText(this, "Khách hàng không tồn tại, không hoạt động hoặc không hợp lệ.",
                                    Toast.LENGTH_LONG).show();
                            finish();
                            return;
                        }
                        String cccd = doc.getString("cccdNumber");
                        String name = doc.getString("fullName");
                        if (cccd != null && etCccdNumber != null) {
                            etCccdNumber.setText(cccd);
                            etCccdNumber.setEnabled(false);
                        }
                        if (name != null && customerName == null) {
                            customerName = name;
                            if (etFullName != null) {
                                etFullName.setText(name);
                                etFullName.setEnabled(false);
                            }
                        }
                        customerLoaded = true;
                        if (btnCaptureFace != null) btnCaptureFace.setEnabled(true);
                    })
                    .addOnFailureListener(this, error -> {
                        Toast.makeText(this, "Không thể tải hồ sơ khách hàng: " + error.getMessage(),
                                Toast.LENGTH_LONG).show();
                        finish();
                    });
        }
    }

    private void captureFace() {
        if (!customerLoaded) {
            Toast.makeText(this, "Đang xác minh hồ sơ khách hàng. Vui lòng thử lại.", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(this, CustomerEkycFaceActivity.class);
        intent.putExtra(CustomerEkycFaceActivity.EXTRA_PURPOSE,
                CustomerEkycFaceActivity.PURPOSE_OFFICER_KYC_REGISTRATION);
        intent.putExtra(CustomerEkycFaceActivity.EXTRA_TARGET_CUSTOMER_UID, customerUid);
        intent.putExtra(CustomerEkycFaceActivity.EXTRA_TARGET_CUSTOMER_NAME, customerName);
        faceCaptureLauncher.launch(intent);
    }

    private void onFaceCaptureResult(ActivityResult result) {
        if (isFinishing() || isDestroyed()) return;
        if (result == null || result.getResultCode() != RESULT_OK || result.getData() == null) {
            Toast.makeText(this, "Chưa nhận được ảnh. Hồ sơ chưa được gửi.", Toast.LENGTH_SHORT).show();
            return;
        }

        Intent data = result.getData();
        String path = data.getStringExtra(CustomerEkycFaceActivity.EXTRA_CAPTURED_IMAGE_PATH);
        boolean challengePassed = data.getBooleanExtra(
                CustomerEkycFaceActivity.EXTRA_FACE_CHALLENGE_PASSED, false);
        File image = resolveCapturedImage(path);
        if (!challengePassed || image == null) {
            deleteTemporaryCaptureIfOwned(path);
            Toast.makeText(this,
                    "Ảnh chụp hoặc kết quả kiểm tra thao tác không hợp lệ. Vui lòng thử lại.",
                    Toast.LENGTH_LONG).show();
            return;
        }

        if (capturedFaceImage != null && capturedFaceImage.exists()) {
            capturedFaceImage.delete();
        }
        capturedFaceImage = image;
        faceChallengePassed = true;
        faceCaptured = true;

        if (tvCaptureStatus != null) {
            tvCaptureStatus.setText("Đã nhận ảnh tạm và hoàn tất chuỗi thao tác khuôn mặt demo ✓");
        }
        if (btnCaptureFace != null) btnCaptureFace.setText("Chụp lại ảnh khuôn mặt");
        // Phase 1 ends at a validated in-app capture handoff. Do not write fake KYC data.
        if (btnSubmit != null) btnSubmit.setEnabled(false);
        Toast.makeText(this,
                "Giai đoạn 1 hoàn tất: ảnh đang nằm tạm trong bộ nhớ riêng của ứng dụng.",
                Toast.LENGTH_LONG).show();
    }

    private void deleteTemporaryCaptureIfOwned(@Nullable String path) {
        if (path == null || path.trim().isEmpty()) return;
        try {
            File candidate = new File(path).getCanonicalFile();
            String cacheRoot = getCacheDir().getCanonicalPath() + File.separator;
            if (candidate.getPath().startsWith(cacheRoot) && candidate.isFile()) {
                candidate.delete();
            }
        } catch (Exception ignored) {
            // Best-effort cleanup; never delete a path outside the app cache.
        }
    }

    @Nullable
    private File resolveCapturedImage(@Nullable String path) {
        if (path == null || path.trim().isEmpty()) return null;
        try {
            File candidate = new File(path).getCanonicalFile();
            String cacheRoot = getCacheDir().getCanonicalPath() + File.separator;
            if (!candidate.getPath().startsWith(cacheRoot)
                    || !candidate.isFile()
                    || !candidate.canRead()
                    || candidate.length() <= 0L
                    || candidate.length() >= 5L * 1024L * 1024L) {
                return null;
            }
            return candidate;
        } catch (Exception error) {
            return null;
        }
    }

    private void submitEkyc() {
        if (!faceCaptured || !faceChallengePassed || capturedFaceImage == null) {
            Toast.makeText(this, "Vui lòng hoàn tất chụp ảnh trước.", Toast.LENGTH_SHORT).show();
            return;
        }
        Toast.makeText(this,
                "Upload Firebase Storage và lưu hồ sơ KYC sẽ được triển khai ở giai đoạn 2. Chưa có dữ liệu nào được gửi.",
                Toast.LENGTH_LONG).show();
    }

    @Override
    protected void onDestroy() {
        if (capturedFaceImage != null && capturedFaceImage.exists()) {
            capturedFaceImage.delete();
        }
        super.onDestroy();
    }
}
