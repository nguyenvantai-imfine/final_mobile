package com.example.ck_mobile.ui.customer;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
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
import java.io.IOException;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class CustomerFaceKycActivity extends BaseSecureActivity {

    private static final String CONSENT_VERSION = "FACE_ONLY_V3_2026-12";

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Executor mainExecutor = command -> mainHandler.post(command);
    private final ExecutorService faceExecutor = Executors.newSingleThreadExecutor();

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
    private FaceImageProcessor faceImageProcessor;
    private FaceFirestoreRepository faceFirestoreRepository;
    private FaceImageData pendingFaceData;
    private File capturedSelfieFile;

    private boolean consentAccepted;
    private boolean cameraStartRequested;
    private boolean cameraBound;
    private boolean mediaReady;
    private boolean submissionInProgress;
    private boolean activityPaused;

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
        FirebaseFirestore.getInstance().collection(FaceFirestoreRepository.COLLECTION)
                .document(uid)
                .get()
                .addOnSuccessListener(document -> {
                    if (isFinishing() || isDestroyed()) return;
                    String status = document.exists()
                            ? document.getString("kycStatus") : null;
                    if ("PENDING_REVIEW".equalsIgnoreCase(status)) {
                        showStatusDialog("Hồ sơ đang chờ Officer xét duyệt.");
                    } else if ("APPROVED".equalsIgnoreCase(status)) {
                        showStatusDialog("Hồ sơ khuôn mặt của bạn đã được Officer phê duyệt.");
                    } else {
                        if ("REJECTED".equalsIgnoreCase(status)) {
                            tvStatus.setText("Hồ sơ trước đã bị từ chối. Bạn có thể chụp và gửi lại.");
                        }
                        showConsentDialog();
                    }
                })
                .addOnFailureListener(error -> {
                    if (isFinishing() || isDestroyed()) return;
                    tvStatus.setText("Không kiểm tra được trạng thái eKYC. Vui lòng thử lại.");
                    Toast.makeText(this, safeMessage(error), Toast.LENGTH_LONG).show();
                    btnCapture.setEnabled(false);
                });
    }

    private void showStatusDialog(@NonNull String message) {
        new MaterialAlertDialogBuilder(this)
                .setTitle("Trạng thái xác thực khuôn mặt")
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
                "TDT Bank sẽ xử lý một ảnh khuôn mặt do bạn chụp để Officer xem xét thủ công.\n\n" +
                "• ML Kit phát hiện khuôn mặt trên thiết bị; ứng dụng tự cắt vùng mặt, xoay đúng chiều, " +
                "thu nhỏ và nén JPEG.\n" +
                "• Ảnh JPEG được chuyển thành Base64 và lưu trực tiếp trong Cloud Firestore.\n" +
                "• Luồng này không ghi video, không tải ảnh lên Firebase Storage và không gửi dữ liệu tới FPT AI.\n" +
                "• Đây là hồ sơ ảnh khuôn mặt để Officer xem xét, không phải xác minh CCCD hoặc đối chiếu danh tính pháp lý.\n" +
                "• Bạn có thể gửi lại hồ sơ nếu hồ sơ trước đó bị từ chối."
        );
        explanation.setTextSize(14);
        content.addView(explanation);

        CheckBox consent = new CheckBox(this);
        consent.setText("Tôi đã đọc và đồng ý cho xử lý, lưu ảnh khuôn mặt theo nội dung trên.");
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
            tvStatus.setText("Bạn chưa cấp quyền Camera. Không thể tiếp tục xác thực khuôn mặt.");
        }
    }

    private void startCamera() {
        if (!consentAccepted || cameraBound || cameraStartRequested || isFinishing() || activityPaused) return;
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            tvStatus.setText("Cần cấp quyền Camera để chụp ảnh khuôn mặt.");
            return;
        }
        cameraStartRequested = true;
        tvStatus.setText("Đang khởi tạo camera trước...");
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            cameraStartRequested = false;
            if (isFinishing() || isDestroyed() || activityPaused) return;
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
                tvStatus.setText("Không thể mở camera trước. Hãy kiểm tra thiết bị và quyền camera.");
                Toast.makeText(this, safeMessage(error), Toast.LENGTH_LONG).show();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void captureSelfie() {
        if (!consentAccepted || !cameraBound || imageCapture == null
                || mediaReady || submissionInProgress) return;

        capturedSelfieFile = new File(getCacheDir(),
                "face-selfie-" + System.currentTimeMillis() + ".jpg");
        ImageCapture.OutputFileOptions output =
                new ImageCapture.OutputFileOptions.Builder(capturedSelfieFile).build();

        btnCapture.setEnabled(false);
        btnRetake.setEnabled(false);
        btnSubmit.setEnabled(false);
        tvCapture.setText("Đang chụp và xử lý khuôn mặt...");
        tvStatus.setText("Đang phát hiện khuôn mặt bằng ML Kit trên thiết bị...");

        imageCapture.takePicture(output, ContextCompat.getMainExecutor(this),
                new ImageCapture.OnImageSavedCallback() {
                    @Override
                    public void onImageSaved(@NonNull ImageCapture.OutputFileResults result) {
                        if (isFinishing() || isDestroyed()) {
                            deleteFile(capturedSelfieFile);
                            return;
                        }
                        if (capturedSelfieFile == null || !capturedSelfieFile.isFile()
                                || capturedSelfieFile.length() <= 0L) {
                            handleCaptureError("Ảnh selfie không hợp lệ. Vui lòng chụp lại.");
                            return;
                        }

                        faceImageProcessor.process(
                                capturedSelfieFile,
                                faceExecutor,
                                mainExecutor,
                                new FaceImageProcessor.Callback() {
                                    @Override
                                    public void onSuccess(@NonNull FaceImageData faceData) {
                                        deleteFile(capturedSelfieFile);
                                        capturedSelfieFile = null;
                                        if (isFinishing() || isDestroyed()) {
                                            recyclePreview(faceData);
                                            return;
                                        }
                                        pendingFaceData = faceData;
                                        ivCroppedFace.setImageBitmap(faceData.previewBitmap);
                                        mediaReady = true;
                                        btnCapture.setEnabled(false);
                                        btnRetake.setEnabled(true);
                                        btnSubmit.setEnabled(true);
                                        tvCapture.setText("Đã phát hiện, cắt và nén khuôn mặt.");
                                        tvStatus.setText("Ảnh đang ở thiết bị; nhấn Gửi hồ sơ để lưu Base64 lên Firestore.");
                                    }

                                    @Override
                                    public void onError(@NonNull Exception error) {
                                        deleteFile(capturedSelfieFile);
                                        capturedSelfieFile = null;
                                        if (!isFinishing() && !isDestroyed()) {
                                            handleCaptureError("Không xử lý được khuôn mặt: " + safeMessage(error));
                                        }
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

    private void handleCaptureError(@NonNull String message) {
        mediaReady = false;
        btnCapture.setEnabled(cameraBound);
        btnRetake.setEnabled(true);
        btnSubmit.setEnabled(false);
        tvStatus.setText(message);
        tvCapture.setText("Chưa chụp được ảnh khuôn mặt.");
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private void resetCapture() {
        if (submissionInProgress) return;
        deleteFile(capturedSelfieFile);
        capturedSelfieFile = null;
        recyclePreview(pendingFaceData);
        pendingFaceData = null;
        mediaReady = false;
        ivCroppedFace.setImageDrawable(null);
        btnCapture.setEnabled(cameraBound);
        btnRetake.setEnabled(false);
        btnSubmit.setEnabled(false);
        tvCapture.setText("Chưa chụp ảnh khuôn mặt.");
        tvStatus.setText("Bạn có thể chụp lại khi camera sẵn sàng.");
    }

    private void submitKyc() {
        if (submissionInProgress || !mediaReady || !consentAccepted || pendingFaceData == null) return;
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            Toast.makeText(this, "Phiên đăng nhập đã hết hạn.", Toast.LENGTH_LONG).show();
            return;
        }

        submissionInProgress = true;
        btnSubmit.setEnabled(false);
        btnCapture.setEnabled(false);
        btnRetake.setEnabled(false);
        tvStatus.setText("Đang lưu ảnh khuôn mặt Base64 vào Cloud Firestore...");

        faceFirestoreRepository.savePendingFace(
                user.getUid(),
                pendingFaceData,
                CONSENT_VERSION,
                unused -> {
                    if (isFinishing() || isDestroyed()) return;
                    tvStatus.setText("Đã lưu hồ sơ. Đang tải lại ảnh từ Firestore để kiểm tra...");
                    faceFirestoreRepository.loadOwnFace(
                            user.getUid(),
                            bitmap -> {
                                if (isFinishing() || isDestroyed()) {
                                    if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
                                    return;
                                }
                                if (bitmap == null) {
                                    submissionFailed("Hồ sơ đã ghi nhưng ảnh trả về rỗng hoặc không giải mã được.");
                                    return;
                                }
                                ivCroppedFace.setImageBitmap(bitmap);
                                submissionInProgress = false;
                                mediaReady = false;
                                recyclePreview(pendingFaceData);
                                pendingFaceData = null;
                                btnSubmit.setEnabled(false);
                                btnCapture.setEnabled(false);
                                btnRetake.setEnabled(false);
                                tvCapture.setText("Hồ sơ đã được gửi và đang chờ Officer xét duyệt.");
                                tvStatus.setText("Đã tải lại ảnh khuôn mặt từ Cloud Firestore thành công.");
                                new MaterialAlertDialogBuilder(this)
                                        .setTitle("Gửi hồ sơ thành công")
                                        .setMessage("Ảnh khuôn mặt đã được lưu trực tiếp trong Firestore. Hồ sơ đang chờ Officer xem xét.")
                                        .setPositiveButton("Hoàn tất", (dialog, which) -> finish())
                                        .setCancelable(false)
                                        .show();
                            },
                            error -> submissionFailed(
                                    "Ảnh đã lưu nhưng không tải lại được từ Firestore: " + safeMessage(error)
                            )
                    );
                },
                error -> submissionFailed(
                        "Không thể lưu ảnh khuôn mặt vào Firestore: " + safeMessage(error)
                )
        );
    }

    private void submissionFailed(@NonNull String message) {
        submissionInProgress = false;
        btnSubmit.setEnabled(mediaReady);
        btnCapture.setEnabled(cameraBound && !mediaReady);
        btnRetake.setEnabled(true);
        tvStatus.setText(message);
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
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
        if (file == null || !file.exists()) return;
        try {
            String root = getCacheDir().getCanonicalPath() + File.separator;
            String path = file.getCanonicalPath();
            if (path.startsWith(root)) file.delete();
        } catch (IOException ignored) {
        }
    }

    private String safeMessage(@Nullable Exception error) {
        String message = error == null ? null : error.getLocalizedMessage();
        return message == null || message.trim().isEmpty()
                ? "Vui lòng thử lại." : message;
    }

    @Override
    protected void onResume() {
        super.onResume();
        activityPaused = false;
        if (consentAccepted && !cameraBound && !cameraStartRequested && !isFinishing()
                && ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            startCamera();
        }
    }

    @Override
    protected void onPause() {
        activityPaused = true;
        cameraStartRequested = false;
        if (cameraProvider != null) cameraProvider.unbindAll();
        cameraBound = false;
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        activityPaused = true;
        if (faceImageProcessor != null) faceImageProcessor.close();
        faceExecutor.shutdownNow();
        deleteFile(capturedSelfieFile);
        recyclePreview(pendingFaceData);
        if (cameraProvider != null) cameraProvider.unbindAll();
        super.onDestroy();
    }
}
