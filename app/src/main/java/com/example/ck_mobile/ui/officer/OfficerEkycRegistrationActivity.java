package com.example.ck_mobile.ui.officer;

import android.content.Intent;
import android.net.Uri;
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
import com.google.firebase.functions.FirebaseFunctions;
import com.google.firebase.functions.FirebaseFunctionsException;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageMetadata;
import com.google.firebase.storage.StorageReference;
import com.google.firebase.storage.UploadTask;

import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * T33: Officer-assisted Customer eKYC registration.
 *
 * The Android client uploads only the image object. A trusted callable validates
 * the Officer/Customer and creates the canonical KYC + audit records.
 */
public class OfficerEkycRegistrationActivity extends BaseSecureActivity {

    public static final String EXTRA_CUSTOMER_UID = "officer_ekyc_customer_uid";
    public static final String EXTRA_CUSTOMER_NAME = "officer_ekyc_customer_name";

    private static final String FUNCTIONS_REGION = "asia-southeast1";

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
    private boolean uploadInProgress = false;
    private boolean storageUploadCompleted = false;
    private boolean submissionCompleted = false;
    private boolean submissionBlocked = false;

    private File capturedFaceImage;
    private String pendingStoragePath;
    private UploadTask activeUploadTask;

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
            btnSubmit.setText("Lưu hồ sơ eKYC");
            btnSubmit.setEnabled(false);
        }

        View backButton = findViewById(R.id.btn_back);
        if (backButton != null) backButton.setOnClickListener(v -> finish());
    }

    private void loadCustomerInfo() {
        if (customerName != null && etFullName != null) {
            etFullName.setText(customerName);
            etFullName.setEnabled(false);
        }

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

    private void captureFace() {
        if (!customerLoaded) {
            Toast.makeText(this, "Đang xác minh hồ sơ khách hàng. Vui lòng thử lại.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (uploadInProgress || storageUploadCompleted || submissionCompleted || submissionBlocked) {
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
        storageUploadCompleted = false;
        pendingStoragePath = null;
        submissionBlocked = false;

        if (tvCaptureStatus != null) {
            tvCaptureStatus.setText("Đã nhận ảnh tạm và hoàn tất chuỗi thao tác khuôn mặt demo ✓");
        }
        if (btnCaptureFace != null) {
            btnCaptureFace.setText("Chụp lại ảnh khuôn mặt");
            btnCaptureFace.setEnabled(true);
        }
        if (btnSubmit != null) {
            btnSubmit.setText("Lưu hồ sơ eKYC");
            btnSubmit.setEnabled(true);
        }
        Toast.makeText(this,
                "Đã nhận ảnh. Nhấn Lưu hồ sơ eKYC để tải ảnh và tạo hồ sơ chờ duyệt.",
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
        if (uploadInProgress || submissionCompleted || submissionBlocked) return;
        if (!customerLoaded || !faceCaptured || !faceChallengePassed
                || capturedFaceImage == null || !capturedFaceImage.isFile()) {
            Toast.makeText(this, "Vui lòng xác minh khách hàng và hoàn tất chụp ảnh trước.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        if (auth.getCurrentUser() == null) {
            Toast.makeText(this, "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.",
                    Toast.LENGTH_LONG).show();
            return;
        }

        if (pendingStoragePath == null) {
            pendingStoragePath = "kyc/" + customerUid + "/capture-" + UUID.randomUUID() + ".jpg";
        }

        uploadInProgress = true;
        setSubmissionControls(false);
        if (storageUploadCompleted) {
            registerKycOnBackend(pendingStoragePath);
        } else {
            uploadCapturedImage(pendingStoragePath);
        }
    }

    private void uploadCapturedImage(String storagePath) {
        if (capturedFaceImage == null || !capturedFaceImage.isFile()) {
            handleSubmissionFailure("Không tìm thấy ảnh tạm. Vui lòng chụp lại.", false);
            return;
        }

        if (tvCaptureStatus != null) tvCaptureStatus.setText("Đang tải ảnh eKYC lên Firebase Storage...");
        StorageReference imageRef;
        StorageMetadata metadata = new StorageMetadata.Builder()
                .setContentType("image/jpeg")
                .build();
        try {
            imageRef = FirebaseStorage.getInstance().getReference().child(storagePath);
            activeUploadTask = imageRef.putFile(Uri.fromFile(capturedFaceImage), metadata);
        } catch (Exception error) {
            handleSubmissionFailure(
                    "Firebase Storage chưa sẵn sàng: " + safeMessage(error),
                    false
            );
            return;
        }
        activeUploadTask.addOnProgressListener(this, snapshot -> {
            if (tvCaptureStatus == null || snapshot.getTotalByteCount() <= 0L) return;
            int percent = (int) (100L * snapshot.getBytesTransferred() / snapshot.getTotalByteCount());
            tvCaptureStatus.setText("Đang tải ảnh eKYC lên Firebase Storage... " + percent + "%");
        });
        activeUploadTask.addOnSuccessListener(this, snapshot -> {
            activeUploadTask = null;
            storageUploadCompleted = true;
            if (btnCaptureFace != null) btnCaptureFace.setEnabled(false);
            if (tvCaptureStatus != null) {
                tvCaptureStatus.setText("Đã tải ảnh lên Storage. Đang tạo hồ sơ eKYC...");
            }
            registerKycOnBackend(storagePath);
        });
        activeUploadTask.addOnFailureListener(this, error -> {
            activeUploadTask = null;
            handleSubmissionFailure(
                    "Không tải được ảnh lên Firebase Storage: " + safeMessage(error),
                    false
            );
        });
    }

    private void registerKycOnBackend(String storagePath) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("customerUid", customerUid);
        payload.put("photoPath", storagePath);
        // This is only the local demo interaction challenge, not trusted biometric proof.
        payload.put("livenessPassed", faceChallengePassed);

        FirebaseFunctions.getInstance(FUNCTIONS_REGION)
                .getHttpsCallable("registerCustomerKyc")
                .call(payload)
                .addOnSuccessListener(this, result -> {
                    uploadInProgress = false;
                    submissionCompleted = true;
                    if (capturedFaceImage != null && capturedFaceImage.exists()) {
                        capturedFaceImage.delete();
                    }
                    capturedFaceImage = null;
                    faceCaptured = false;
                    pendingStoragePath = null;

                    if (tvCaptureStatus != null) {
                        tvCaptureStatus.setText("Đã lưu hồ sơ eKYC. Trạng thái hiện tại: ĐANG CHỜ DUYỆT.");
                    }
                    if (btnCaptureFace != null) {
                        btnCaptureFace.setEnabled(false);
                        btnCaptureFace.setText("Đã hoàn tất đăng ký");
                    }
                    if (btnSubmit != null) {
                        btnSubmit.setEnabled(false);
                        btnSubmit.setText("Đã lưu hồ sơ eKYC");
                    }
                    View backButton = findViewById(R.id.btn_back);
                    if (backButton != null) backButton.setEnabled(true);
                    Toast.makeText(this,
                            "Đăng ký eKYC thành công. Hồ sơ đang chờ Officer duyệt.",
                            Toast.LENGTH_LONG).show();
                })
                .addOnFailureListener(this, error -> {
                    boolean permanent = isPermanentRegistrationFailure(error);
                    handleSubmissionFailure(
                            "Ảnh đã tải lên nhưng chưa lưu được hồ sơ eKYC: " + safeMessage(error),
                            permanent
                    );
                });
    }

    private boolean isPermanentRegistrationFailure(Exception error) {
        if (!(error instanceof FirebaseFunctionsException)) return false;
        FirebaseFunctionsException.Code code = ((FirebaseFunctionsException) error).getCode();
        return code == FirebaseFunctionsException.Code.ALREADY_EXISTS
                || code == FirebaseFunctionsException.Code.FAILED_PRECONDITION
                || code == FirebaseFunctionsException.Code.PERMISSION_DENIED
                || code == FirebaseFunctionsException.Code.INVALID_ARGUMENT
                || code == FirebaseFunctionsException.Code.NOT_FOUND;
    }

    private String safeMessage(Exception error) {
        String message = error == null ? null : error.getLocalizedMessage();
        return message == null || message.trim().isEmpty() ? "Vui lòng thử lại." : message;
    }

    private void handleSubmissionFailure(String message, boolean permanent) {
        uploadInProgress = false;
        submissionBlocked = permanent;
        if (permanent) {
            storageUploadCompleted = false;
            pendingStoragePath = null;
        }
        if (tvCaptureStatus != null) {
            tvCaptureStatus.setText(message + (permanent
                    ? "\nKhông thể tiếp tục với hồ sơ hiện tại. Hãy quay lại danh sách khách hàng và kiểm tra trạng thái eKYC."
                    : "\nBạn có thể nhấn thử lại; ảnh đã tải lên sẽ được tái sử dụng nếu còn hợp lệ."));
        }
        if (btnCaptureFace != null) {
            btnCaptureFace.setEnabled(!permanent && !storageUploadCompleted);
        }
        if (btnSubmit != null) {
            btnSubmit.setEnabled(!permanent);
            btnSubmit.setText(storageUploadCompleted
                    ? "Thử lưu hồ sơ eKYC lại"
                    : "Thử tải ảnh và lưu lại");
        }
        View backButton = findViewById(R.id.btn_back);
        if (backButton != null) backButton.setEnabled(true);
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private void setSubmissionControls(boolean enabled) {
        if (btnSubmit != null) {
            btnSubmit.setEnabled(enabled);
            btnSubmit.setText(enabled ? "Lưu hồ sơ eKYC" : "Đang xử lý...");
        }
        if (btnCaptureFace != null) btnCaptureFace.setEnabled(false);
    }

    @Override
    protected void onDestroy() {
        if (activeUploadTask != null && activeUploadTask.isInProgress()) {
            activeUploadTask.cancel();
        }
        if (capturedFaceImage != null && capturedFaceImage.exists()) {
            capturedFaceImage.delete();
        }
        super.onDestroy();
    }
}
