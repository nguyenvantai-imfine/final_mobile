package com.example.ck_mobile.ui.customer;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;

import com.example.ck_mobile.R;
import com.example.ck_mobile.repository.FaceFirestoreRepository;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.example.ck_mobile.utils.FaceImageData;
import com.example.ck_mobile.utils.FaceImageProcessor;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Customer face-image enrollment for manual Officer review.
 *
 * This screen does not record video, call FPT AI, upload to Firebase Storage,
 * or claim biometric identity/liveness verification. It stores only a compact
 * cropped JPEG as Base64 in biometric_faces/{uid}.
 */
public class CustomerFaceKycActivity extends BaseSecureActivity {

    private static final String CONSENT_VERSION = FaceFirestoreRepository.CONSENT_VERSION;
    private static final long MAX_SELFIE_BYTES = 5L * 1024L * 1024L;

    private FrameLayout cameraFrame;
    private PreviewView previewView;
    private TextView tvStatus;
    private TextView tvAccount;
    private TextView tvCapture;
    private Button btnCapture;
    private Button btnRetake;
    private Button btnSubmit;
    private ImageView ivCroppedFace;

    private ProcessCameraProvider cameraProvider;
    private ImageCapture imageCapture;
    private boolean consentAccepted;
    private boolean cameraBound;
    private boolean submissionInProgress;
    private boolean mediaReady;

    private File capturedSelfieFile;
    private FaceImageProcessor faceImageProcessor;
    private FaceFirestoreRepository faceFirestoreRepository;
    private FaceImageData pendingFaceData;
    private final ExecutorService faceExecutor = Executors.newSingleThreadExecutor();

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_CUSTOMER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_customer_face_kyc);
        AuthSessionHelper.applySystemBarInsets(findViewById(android.R.id.content));

        cameraFrame = findViewById(R.id.frame_face_kyc_camera);
        tvStatus = findViewById(R.id.tv_face_kyc_status);
        tvAccount = findViewById(R.id.tv_face_kyc_account);
        tvCapture = findViewById(R.id.tv_face_kyc_capture_state);
        btnCapture = findViewById(R.id.btn_face_kyc_capture);
        btnRetake = findViewById(R.id.btn_face_kyc_retake);
        btnSubmit = findViewById(R.id.btn_face_kyc_submit);
        ivCroppedFace = findViewById(R.id.iv_face_kyc_crop_preview);

        faceImageProcessor = new FaceImageProcessor();
        faceFirestoreRepository = new FaceFirestoreRepository();

        previewView = new PreviewView(this);
        previewView.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
        previewView.setScaleType(PreviewView.ScaleType.FILL_CENTER);
        cameraFrame.addView(previewView, 0, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));

        btnCapture.setEnabled(false);
        btnSubmit.setEnabled(false);
        btnRetake.setEnabled(false);
        btnCapture.setOnClickListener(v -> captureSelfie());
        btnRetake.setOnClickListener(v -> resetCapture());
        btnSubmit.setOnClickListener(v -> submitKyc());
        findViewById(R.id.btn_face_kyc_back).setOnClickListener(v -> finish());

        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            Toast.makeText(this, "Phiên đăng nhập đã hết hạn.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        String email = user.getEmail();
        tvAccount.setText(email == null ? "Tài khoản đang đăng nhập" : email);
        checkExistingKyc(user.getUid());
    }

    private void checkExistingKyc(@NonNull String uid) {
        tvStatus.setText("Đang kiểm tra trạng thái hồ sơ eKYC...");
        FirebaseFirestore.getInstance()
                .collection(FaceFirestoreRepository.COLLECTION)
                .document(uid)
                .get()
                .addOnSuccessListener(this, document -> {
                    if (isFinishing() || isDestroyed()) return;
                    String status = document.exists()
                            ? document.getString("kycStatus") : null;

                    if (FaceFirestoreRepository.STATUS_PENDING_REVIEW.equalsIgnoreCase(status)) {
                        showExistingStatus(
                                "Hồ sơ đang chờ duyệt",
                                "Ảnh khuôn mặt của bạn đã được gửi. Officer đang xem xét hồ sơ."
                        );
                    } else if (FaceFirestoreRepository.STATUS_APPROVED.equalsIgnoreCase(status)) {
                        showExistingStatus(
                                "Hồ sơ đã được phê duyệt",
                                "Bạn đã hoàn tất bước đăng ký khuôn mặt. Không cần gửi lại."
                        );
                    } else {
                        if (FaceFirestoreRepository.STATUS_REJECTED.equalsIgnoreCase(status)) {
                            String note = document.getString("reviewNote");
                            tvStatus.setText("Hồ sơ trước đã bị từ chối. "
                                    + (note == null || note.trim().isEmpty()
                                    ? "Bạn có thể chụp lại và gửi hồ sơ mới."
                                    : "Lý do: " + note));
                        }
                        showConsentDialog();
                    }
                })
                .addOnFailureListener(this, error -> {
                    if (!isFinishing() && !isDestroyed()) {
                        tvStatus.setText("Không kiểm tra được trạng thái hồ sơ. Vui lòng thử lại.");
                        Toast.makeText(this, safeMessage(error), Toast.LENGTH_LONG).show();
                        btnCapture.setEnabled(false);
                    }
                });
    }

    private void showExistingStatus(String title, String message) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("Đóng", (dialog, which) -> finish())
                .setCancelable(false)
                .show();
    }

    private void showConsentDialog() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        content.setPadding(pad, dp(8), pad, dp(4));

        TextView explanation = new TextView(this);
        explanation.setText(
                "TDT Bank sẽ xử lý ảnh khuôn mặt bạn chụp để lưu hồ sơ eKYC và để Officer xem xét thủ công.\n\n"
                + "• Camera trước chụp một ảnh; ML Kit phát hiện khuôn mặt lớn nhất và ứng dụng cắt ảnh trên thiết bị.\n"
                + "• Ảnh được thu nhỏ, nén JPEG và lưu dưới dạng Base64 trong Cloud Firestore.\n"
                + "• Luồng này không ghi video, không dùng FPT AI, không tải ảnh lên Firebase Storage.\n"
                + "• Phát hiện khuôn mặt không đồng nghĩa với xác minh danh tính hoặc chống giả mạo.\n"
                + "• Nếu hồ sơ được duyệt, ứng dụng sẽ yêu cầu kiểm tra khuôn mặt trong luồng giao dịch giá trị cao; phần đối sánh sinh trắc học cần mô hình nhận diện được cấp phép và kiểm thử riêng."
        );
        explanation.setTextSize(14);
        content.addView(explanation);

        CheckBox consent = new CheckBox(this);
        consent.setText("Tôi đã đọc và đồng ý cho TDT Bank xử lý ảnh khuôn mặt theo nội dung trên.");
        consent.setPadding(0, dp(12), 0, 0);
        content.addView(consent);

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Đồng ý xử lý dữ liệu khuôn mặt")
                .setView(content)
                .setNegativeButton("Không đồng ý", (d, which) -> finish())
                .setPositiveButton("Đồng ý và tiếp tục", null)
                .create();
        dialog.setCancelable(false);
        dialog.setOnShowListener(ignored -> {
            Button positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            positive.setEnabled(false);
            consent.setOnCheckedChangeListener((button, checked) -> positive.setEnabled(checked));
            positive.setOnClickListener(v -> {
                consentAccepted = true;
                dialog.dismiss();
                requestCameraPermission();
            });
        });
        dialog.show();
    }

    private void requestCameraPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            startCamera();
        } else {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, 4101);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != 4101) return;
        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startCamera();
        } else {
            tvStatus.setText("Bạn chưa cấp quyền Camera. Không thể tiếp tục đăng ký khuôn mặt.");
        }
    }

    private void startCamera() {
        if (!consentAccepted || cameraBound || isFinishing()) return;
        tvStatus.setText("Đang khởi tạo camera trước...");
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            if (isFinishing() || isDestroyed()) return;
            try {
                cameraProvider = future.get();
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(previewView.getSurfaceProvider());

                imageCapture = new ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build();

                cameraProvider.unbindAll();
                cameraProvider.bindToLifecycle(
                        this,
                        CameraSelector.DEFAULT_FRONT_CAMERA,
                        preview,
                        imageCapture
                );
                cameraBound = true;
                btnCapture.setEnabled(!mediaReady && !submissionInProgress);
                btnRetake.setEnabled(mediaReady && !submissionInProgress);
                btnSubmit.setEnabled(mediaReady && !submissionInProgress);
                tvStatus.setText("Camera trước đã sẵn sàng. Giữ khuôn mặt rõ nét trong khung hình.");
            } catch (Exception error) {
                cameraBound = false;
                tvStatus.setText("Không thể mở camera trước. Vui lòng kiểm tra thiết bị và quyền camera.");
                Toast.makeText(this, safeMessage(error), Toast.LENGTH_LONG).show();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void captureSelfie() {
        if (!consentAccepted || !cameraBound || imageCapture == null
                || mediaReady || submissionInProgress) {
            return;
        }
        if (auth.getCurrentUser() == null) {
            Toast.makeText(this, "Phiên đăng nhập đã hết hạn.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        capturedSelfieFile = new File(
                getCacheDir(), "face-selfie-" + UUID.randomUUID() + ".jpg"
        );
        ImageCapture.OutputFileOptions output =
                new ImageCapture.OutputFileOptions.Builder(capturedSelfieFile).build();

        btnCapture.setEnabled(false);
        btnRetake.setEnabled(false);
        btnSubmit.setEnabled(false);
        tvCapture.setText("Đang chụp và xử lý ảnh khuôn mặt...");
        tvStatus.setText("Đang phát hiện và cắt khuôn mặt trên thiết bị...");

        imageCapture.takePicture(output, ContextCompat.getMainExecutor(this),
                new ImageCapture.OnImageSavedCallback() {
                    @Override
                    public void onImageSaved(@NonNull ImageCapture.OutputFileResults result) {
                        if (isFinishing() || isDestroyed()) {
                            deleteFile(capturedSelfieFile);
                            return;
                        }
                        if (capturedSelfieFile == null || !capturedSelfieFile.isFile()
                                || capturedSelfieFile.length() <= 0L
                                || capturedSelfieFile.length() > MAX_SELFIE_BYTES) {
                            handleCaptureError("Ảnh selfie không hợp lệ hoặc quá lớn. Vui lòng chụp lại.");
                            return;
                        }

                        faceImageProcessor.process(
                                capturedSelfieFile,
                                faceExecutor,
                                ContextCompat.getMainExecutor(CustomerFaceKycActivity.this),
                                new FaceImageProcessor.Callback() {
                                    @Override
                                    public void onSuccess(@NonNull FaceImageData faceData) {
                                        if (isFinishing() || isDestroyed()) {
                                            recyclePreview(faceData);
                                            return;
                                        }
                                        clearPendingPreview();
                                        pendingFaceData = faceData;
                                        ivCroppedFace.setImageBitmap(faceData.previewBitmap);
                                        mediaReady = true;
                                        btnCapture.setEnabled(false);
                                        btnRetake.setEnabled(true);
                                        btnSubmit.setEnabled(true);
                                        tvCapture.setText("Đã cắt và nén ảnh khuôn mặt. Sẵn sàng gửi hồ sơ.");
                                        tvStatus.setText("Ảnh đang ở bộ nhớ tạm của thiết bị; chưa được ghi lên Firestore.");
                                    }

                                    @Override
                                    public void onError(@NonNull Exception error) {
                                        if (isFinishing() || isDestroyed()) return;
                                        handleCaptureError("Không xử lý được khuôn mặt: " + safeMessage(error));
                                    }
                                }
                        );
                    }

                    @Override
                    public void onError(@NonNull ImageCaptureException exception) {
                        handleCaptureError("Không thể chụp ảnh selfie: " + safeMessage(exception));
                    }
                });
    }

    private void handleCaptureError(String message) {
        deleteFile(capturedSelfieFile);
        capturedSelfieFile = null;
        mediaReady = false;
        btnCapture.setEnabled(cameraBound);
        btnRetake.setEnabled(false);
        btnSubmit.setEnabled(false);
        tvStatus.setText(message);
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private void resetCapture() {
        if (submissionInProgress) return;
        deleteFile(capturedSelfieFile);
        capturedSelfieFile = null;
        clearPendingPreview();
        mediaReady = false;
        ivCroppedFace.setImageDrawable(null);
        btnCapture.setEnabled(cameraBound && consentAccepted);
        btnRetake.setEnabled(false);
        btnSubmit.setEnabled(false);
        tvCapture.setText("Chưa chụp ảnh khuôn mặt.");
        tvStatus.setText("Sẵn sàng chụp lại ảnh khuôn mặt.");
    }

    private void submitKyc() {
        if (submissionInProgress || !mediaReady || !consentAccepted || pendingFaceData == null) return;

        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            Toast.makeText(this, "Phiên đăng nhập đã hết hạn.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        submissionInProgress = true;
        btnSubmit.setEnabled(false);
        btnCapture.setEnabled(false);
        btnRetake.setEnabled(false);
        tvStatus.setText("Đang lưu ảnh Base64 và hồ sơ chờ duyệt vào Cloud Firestore...");

        faceFirestoreRepository.submitForOfficerReview(
                user.getUid(),
                pendingFaceData,
                CONSENT_VERSION,
                unused -> {
                    if (isFinishing() || isDestroyed()) return;
                    mediaReady = false;
                    submissionInProgress = false;
                    deleteFile(capturedSelfieFile);
                    capturedSelfieFile = null;
                    tvCapture.setText("Hồ sơ đã được gửi đến Officer.");
                    tvStatus.setText("Đã lưu Firestore với trạng thái PENDING_REVIEW. Đang tải lại ảnh đã lưu...");

                    faceFirestoreRepository.loadOwnFace(
                            user.getUid(),
                            bitmap -> {
                                if (isFinishing() || isDestroyed()) return;
                                if (bitmap == null) {
                                    tvStatus.setText("Hồ sơ đã lưu, nhưng ảnh tải lại rỗng hoặc không giải mã được.");
                                } else {
                                    ivCroppedFace.setImageBitmap(bitmap);
                                    tvStatus.setText("Đã tải và hiển thị lại ảnh từ Cloud Firestore. Hồ sơ đang chờ Officer duyệt.");
                                }
                            },
                            readError -> {
                                if (!isFinishing() && !isDestroyed()) {
                                    tvStatus.setText("Hồ sơ đã gửi thành công; không tải lại được ảnh: "
                                            + safeMessage(readError));
                                }
                            }
                    );

                    new MaterialAlertDialogBuilder(this)
                            .setTitle("Gửi hồ sơ thành công")
                            .setMessage("Ảnh khuôn mặt đã được lưu vào Firestore. Hồ sơ đang chờ Bank Officer xét duyệt.")
                            .setPositiveButton("Hoàn tất", (dialog, which) -> finish())
                            .setCancelable(false)
                            .show();
                },
                error -> submissionFailed(
                        "Không thể lưu hồ sơ lên Firestore: " + safeMessage(error)
                )
        );
    }

    private void submissionFailed(String message) {
        submissionInProgress = false;
        btnSubmit.setEnabled(mediaReady);
        btnCapture.setEnabled(cameraBound && !mediaReady);
        btnRetake.setEnabled(mediaReady);
        tvStatus.setText(message);
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private void clearPendingPreview() {
        if (pendingFaceData != null) recyclePreview(pendingFaceData);
        pendingFaceData = null;
    }

    private void recyclePreview(@Nullable FaceImageData data) {
        if (data != null && data.previewBitmap != null && !data.previewBitmap.isRecycled()) {
            data.previewBitmap.recycle();
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void deleteFile(@Nullable File file) {
        if (file != null && file.exists()) {
            try {
                String root = getCacheDir().getCanonicalPath() + File.separator;
                String path = file.getCanonicalPath();
                if (path.startsWith(root)) file.delete();
            } catch (Exception ignored) {
                // Best-effort cleanup limited to this Activity's private cache.
            }
        }
    }

    private String safeMessage(Exception error) {
        String message = error == null ? null : error.getLocalizedMessage();
        return message == null || message.trim().isEmpty() ? "Vui lòng thử lại." : message;
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (consentAccepted && !cameraBound && !isFinishing()) startCamera();
    }

    @Override
    protected void onPause() {
        if (cameraProvider != null) cameraProvider.unbindAll();
        cameraBound = false;
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (cameraProvider != null) cameraProvider.unbindAll();
        if (faceImageProcessor != null) faceImageProcessor.close();
        faceExecutor.shutdownNow();
        deleteFile(capturedSelfieFile);
        clearPendingPreview();
        super.onDestroy();
    }
}
