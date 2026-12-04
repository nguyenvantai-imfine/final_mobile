package com.example.ck_mobile.ui.customer;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.media.Image;
import android.os.Bundle;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.Lifecycle;

import com.example.ck_mobile.R;
import com.example.ck_mobile.repository.FaceFirestoreRepository;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.example.ck_mobile.utils.FaceChallengeState;
import com.example.ck_mobile.utils.FaceImageData;
import com.example.ck_mobile.utils.FaceImageProcessor;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;

import java.io.File;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public class CustomerEkycFaceActivity extends BaseSecureActivity {
    public static final String EXTRA_PURPOSE = "face_challenge_purpose";
    public static final String PURPOSE_TRANSACTION_AUTH = "TRANSACTION_AUTH";
    public static final String PURPOSE_OFFICER_KYC_REGISTRATION = "OFFICER_KYC_REGISTRATION";
    public static final String PURPOSE_LOGIN = "LOGIN";
    public static final String EXTRA_FACE_VERIFIED = "face_verified";
    public static final String EXTRA_FACE_CHECKED_AT = "face_checked_at";
    public static final String EXTRA_TARGET_CUSTOMER_UID = "face_target_customer_uid";
    public static final String EXTRA_TARGET_CUSTOMER_NAME = "face_target_customer_name";
    public static final String EXTRA_CAPTURED_IMAGE_PATH = "face_captured_image_path";
    public static final String EXTRA_FACE_CHALLENGE_PASSED = "face_challenge_passed";

    private FrameLayout cameraFrame;
    private View btnCapture;
    private View btnRetake;
    private TextView tvDetectionStatus;
    private TextView tvChallengeResult;
    private TextView tvIdentityResult;
    private TextView tvCameraBadge;
    private TextView tvCustomerName;
    private TextView tvCustomerCccd;

    private PreviewView previewView;
    private ProcessCameraProvider cameraProvider;
    private ImageCapture imageCapture;
    private FaceDetector faceDetector;
    private FaceImageProcessor faceImageProcessor;
    private FaceFirestoreRepository faceFirestoreRepository;
    private ExecutorService cameraExecutor;
    private final AtomicBoolean processingFrame = new AtomicBoolean(false);
    private final FaceChallengeState challengeState = new FaceChallengeState();

    private boolean cameraStartRequested;
    private boolean cameraBound;
    private File capturedImageFile;
    private volatile String lastUiKey = "";
    private boolean transactionAuthorizationMode;
    private boolean officerRegistrationMode;
    private boolean loginMode;
    private boolean preserveCapturedImageForCaller;
    private String targetCustomerUid;
    private String targetCustomerName;

    @Override
    protected boolean allowUnauthenticatedSession() {
        String capturePurpose = getIntent() != null ? getIntent().getStringExtra(EXTRA_PURPOSE) : null;
        return PURPOSE_LOGIN.equals(capturePurpose)
                || PURPOSE_TRANSACTION_AUTH.equals(capturePurpose);
    }

    private final ActivityResultLauncher<String> cameraPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    startCamera();
                } else {
                    showDetectionMessage(
                            "Bạn chưa cấp quyền Camera. Hãy bật quyền Camera trong Cài đặt để tiếp tục.",
                            challengeState.getStage()
                    );
                    Toast.makeText(this, "Cần quyền Camera để quét khuôn mặt.", Toast.LENGTH_LONG).show();
                    if (transactionAuthorizationMode) {
                        setResult(RESULT_CANCELED);
                        finish();
                    }
                }
            });

    @Override
    protected String getRequiredRole() {
        // This Activity is shared by Customer transaction checks and Officer-assisted
        // KYC capture. The Officer path is enabled only for an explicit internal intent
        // carrying a target Customer UID; all other purposes remain Customer-only.
        return isOfficerRegistrationRequest()
                ? AuthSessionHelper.ROLE_OFFICER
                : AuthSessionHelper.ROLE_CUSTOMER;
    }

    private boolean isOfficerRegistrationRequest() {
        Intent intent = getIntent();
        if (intent == null
                || !PURPOSE_OFFICER_KYC_REGISTRATION.equals(intent.getStringExtra(EXTRA_PURPOSE))) {
            return false;
        }
        String uid = intent.getStringExtra(EXTRA_TARGET_CUSTOMER_UID);
        return uid != null && !uid.trim().isEmpty();
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_customer_ekyc_face);
        AuthSessionHelper.applySystemBarInsets(findViewById(android.R.id.content));
        String capturePurpose = getIntent().getStringExtra(EXTRA_PURPOSE);
        loginMode = PURPOSE_LOGIN.equals(capturePurpose);
        transactionAuthorizationMode = PURPOSE_TRANSACTION_AUTH.equals(capturePurpose);
        officerRegistrationMode = PURPOSE_OFFICER_KYC_REGISTRATION.equals(capturePurpose)
                && getIntent().getStringExtra(EXTRA_TARGET_CUSTOMER_UID) != null
                && !getIntent().getStringExtra(EXTRA_TARGET_CUSTOMER_UID).trim().isEmpty();
        targetCustomerUid = getIntent().getStringExtra(EXTRA_TARGET_CUSTOMER_UID);
        targetCustomerName = getIntent().getStringExtra(EXTRA_TARGET_CUSTOMER_NAME);

        cameraFrame = findViewById(R.id.frame_customer_face_preview);
        btnCapture = findViewById(R.id.btn_continue_step3);
        btnRetake = findViewById(R.id.btn_retake);
        tvDetectionStatus = findViewById(R.id.tv_face_detection_status);
        tvChallengeResult = findViewById(R.id.tv_face_challenge_result);
        tvIdentityResult = findViewById(R.id.tv_face_identity_result);
        tvCameraBadge = findViewById(R.id.tv_face_camera_badge);
        tvCustomerName = findViewById(R.id.tv_face_customer_name);
        tvCustomerCccd = findViewById(R.id.tv_face_customer_cccd);

        cameraExecutor = Executors.newSingleThreadExecutor();
        faceImageProcessor = new FaceImageProcessor();
        faceFirestoreRepository = new FaceFirestoreRepository();
        FaceDetectorOptions detectorOptions = new FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
                .enableTracking()
                .build();
        faceDetector = FaceDetection.getClient(detectorOptions);

        previewView = new PreviewView(this);
        previewView.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
        previewView.setScaleType(PreviewView.ScaleType.FIT_CENTER);
        cameraFrame.addView(previewView, 0, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));

        btnCapture.setEnabled(false);
        btnCapture.setAlpha(0.45f);
        btnCapture.setOnClickListener(v -> captureFaceImage());
        btnRetake.setOnClickListener(v -> resetCaptureAndChallenge());
        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
        findViewById(R.id.btn_more_options).setOnClickListener(v ->
                Toast.makeText(this,
                        "Bước này chỉ phát hiện khuôn mặt và nhận biết thao tác cơ bản.",
                        Toast.LENGTH_LONG).show());

        tvDetectionStatus.setText("Đang khởi tạo camera...");
        tvChallengeResult.setText("Chưa hoàn thành");
        tvIdentityResult.setText(transactionAuthorizationMode
                ? "Chưa hoàn tất kiểm tra khuôn mặt cho giao dịch"
                : (loginMode ? "Chưa xác thực sinh trắc học để đăng nhập" : "Chưa đối chiếu CCCD hoặc danh tính"));
        tvCameraBadge.setText("Đang mở camera");
        if (loginMode) {
            TextView captureAction = findViewById(R.id.tv_face_capture_action);
            if (captureAction != null) {
                captureAction.setText("Đăng nhập bằng Sinh trắc học");
            }
            TextView title = findViewById(R.id.tv_face_customer_name);
            if (title != null) title.setText("Đăng nhập Sinh trắc học eKYC");
            tvCustomerCccd.setText("Xác thực thao tác khuôn mặt Face Liveness để đăng nhập");
        } else if (transactionAuthorizationMode) {
            TextView captureAction = findViewById(R.id.tv_face_capture_action);
            if (captureAction != null) {
                captureAction.setText(R.string.face_challenge_confirm);
            }
            TextView title = findViewById(R.id.tv_face_customer_name);
            if (title != null) title.setText("Xác thực giao dịch giá trị cao (demo)");
            tvCustomerCccd.setText("Kiểm tra thao tác khuôn mặt • Không xác minh danh tính");
        } else if (officerRegistrationMode) {
            TextView title = findViewById(R.id.tv_face_customer_name);
            if (title != null) title.setText("Ghi nhận ảnh eKYC cho khách hàng (demo)");
            tvCustomerCccd.setText("Ảnh hỗ trợ hồ sơ • Chưa xác minh danh tính/CCCD");
        }
        loadCustomerDisplayName();

        if (hasCameraPermission()) {
            startCamera();
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (hasCameraPermission() && !cameraBound && !cameraStartRequested) {
            startCamera();
        }
    }

    @Override
    protected void onPause() {
        if (cameraProvider != null) {
            cameraProvider.unbindAll();
        }
        cameraBound = false;
        cameraStartRequested = false;
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (cameraProvider != null) {
            cameraProvider.unbindAll();
        }
        if (faceDetector != null) {
            faceDetector.close();
        }
        if (faceImageProcessor != null) {
            faceImageProcessor.close();
        }
        if (cameraExecutor != null) {
            cameraExecutor.shutdown();
        }
        if (!preserveCapturedImageForCaller
                && capturedImageFile != null && capturedImageFile.exists()) {
            // Transaction/customer previews remain temporary and are cleaned here.
            // Officer KYC registration takes ownership of its temporary cache file
            // through the Activity Result contract and must clean it after use.
            capturedImageFile.delete();
        }
        super.onDestroy();
    }

    private boolean hasCameraPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void startCamera() {
        if (!hasCameraPermission() || cameraStartRequested || cameraBound || isFinishing()) return;
        cameraStartRequested = true;

        ListenableFuture<ProcessCameraProvider> providerFuture =
                ProcessCameraProvider.getInstance(this);
        providerFuture.addListener(() -> {
            cameraStartRequested = false;
            if (isFinishing() || isDestroyed()
                    || !getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.STARTED)) {
                return;
            }

            try {
                cameraProvider = providerFuture.get();
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(previewView.getSurfaceProvider());

                imageCapture = new ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build();

                ImageAnalysis imageAnalysis = new ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build();
                imageAnalysis.setAnalyzer(cameraExecutor, this::analyzeFrame);

                cameraProvider.unbindAll();
                cameraProvider.bindToLifecycle(
                        this,
                        CameraSelector.DEFAULT_FRONT_CAMERA,
                        preview,
                        imageCapture,
                        imageAnalysis
                );
                cameraBound = true;
                tvCameraBadge.setText("Camera trước đang hoạt động");
                showDetectionMessage(
                        "Đưa một khuôn mặt vào giữa khung hình để bắt đầu.",
                        challengeState.getStage()
                );
            } catch (Exception error) {
                showDetectionMessage(
                        "Không thể mở camera trước trên thiết bị này. Hãy kiểm tra camera và quyền truy cập.",
                        challengeState.getStage()
                );
                Toast.makeText(this, "Không mở được camera: " + safeMessage(error),
                        Toast.LENGTH_LONG).show();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void analyzeFrame(@NonNull ImageProxy imageProxy) {
        if (!processingFrame.compareAndSet(false, true)) {
            imageProxy.close();
            return;
        }

        Image mediaImage = imageProxy.getImage();
        if (mediaImage == null || faceDetector == null) {
            imageProxy.close();
            processingFrame.set(false);
            return;
        }

        try {
            InputImage inputImage = InputImage.fromMediaImage(
                    mediaImage,
                    imageProxy.getImageInfo().getRotationDegrees()
            );

            faceDetector.process(inputImage)
                    .addOnSuccessListener(faces -> handleFaces(faces, imageProxy))
                    .addOnFailureListener(error ->
                            showDetectionMessage(
                                    "Không phân tích được khung hình. Hãy giữ camera ổn định.",
                                    challengeState.getStage()
                            ))
                    .addOnCompleteListener(task -> {
                        imageProxy.close();
                        processingFrame.set(false);
                    });
        } catch (Exception error) {
            imageProxy.close();
            processingFrame.set(false);
            showDetectionMessage("Không đọc được hình ảnh từ camera.", challengeState.getStage());
        }
    }

    private void handleFaces(List<Face> faces, ImageProxy imageProxy) {
        if (faces == null || faces.isEmpty()) {
            challengeState.reset();
            showDetectionMessage("Chưa phát hiện khuôn mặt. Hãy nhìn vào camera.",
                    challengeState.getStage());
            return;
        }

        if (faces.size() != 1) {
            challengeState.reset();
            showDetectionMessage("Phát hiện nhiều khuôn mặt. Chỉ để một người trong khung hình.",
                    challengeState.getStage());
            return;
        }

        Face face = faces.get(0);
        int rotation = imageProxy.getImageInfo().getRotationDegrees();
        int orientedWidth = (rotation == 90 || rotation == 270)
                ? imageProxy.getHeight() : imageProxy.getWidth();
        int orientedHeight = (rotation == 90 || rotation == 270)
                ? imageProxy.getWidth() : imageProxy.getHeight();

        Rect bounds = face.getBoundingBox();
        float widthRatio = bounds.width() / (float) Math.max(1, orientedWidth);
        float centerX = bounds.exactCenterX() / (float) Math.max(1, orientedWidth);
        float centerY = bounds.exactCenterY() / (float) Math.max(1, orientedHeight);
        boolean aligned = widthRatio >= 0.18f && widthRatio <= 0.78f
                && centerX >= 0.22f && centerX <= 0.78f
                && centerY >= 0.18f && centerY <= 0.82f;

        FaceChallengeState.Stage previous = challengeState.getStage();
        challengeState.update(
                aligned,
                face.getLeftEyeOpenProbability(),
                face.getRightEyeOpenProbability(),
                face.getHeadEulerAngleY()
        );

        String detectionMessage = aligned
                ? "Đã phát hiện một khuôn mặt trong khung hình."
                : "Hãy căn khuôn mặt vào giữa khung và giữ khoảng cách vừa phải.";
        if (previous != challengeState.getStage() || !aligned) {
            showDetectionMessage(detectionMessage, challengeState.getStage());
        }
    }

    private void showDetectionMessage(String detectionMessage, FaceChallengeState.Stage stage) {
        String key = stage.name() + "|" + detectionMessage;
        if (key.equals(lastUiKey) || isFinishing() || isDestroyed()) return;
        lastUiKey = key;

        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;
            tvDetectionStatus.setText(detectionMessage);
            tvCameraBadge.setText("Camera trước đang hoạt động");
            tvChallengeResult.setText(stage == FaceChallengeState.Stage.READY
                    ? "Hoàn tất chuỗi thao tác (không phải xác minh danh tính)"
                    : "Đang thực hiện: " + stageLabel(stage));
            tvIdentityResult.setText("Chưa đối chiếu CCCD hoặc dữ liệu sinh trắc học gốc");

            boolean readyToCapture = stage == FaceChallengeState.Stage.READY
                    && capturedImageFile == null;
            btnCapture.setEnabled(readyToCapture);
            btnCapture.setAlpha(readyToCapture ? 1.0f : 0.45f);
        });
    }

    private String stageLabel(FaceChallengeState.Stage stage) {
        switch (stage) {
            case ALIGN_FACE:
                return "Căn khuôn mặt vào giữa khung hình";
            case BLINK_CLOSE:
                return "Mở mắt tự nhiên rồi chớp mắt";
            case BLINK_OPEN:
                return "Mở mắt lại sau khi chớp";
            case TURN_HEAD:
                return "Quay đầu nhẹ sang một bên";
            case LOOK_FORWARD:
                return "Nhìn thẳng lại camera";
            case READY:
                return "Có thể chụp ảnh";
            default:
                return "Đang xử lý";
        }
    }

    private void captureFaceImage() {
        if (!challengeState.isReady() || imageCapture == null || !cameraBound) {
            Toast.makeText(this, "Hãy hoàn thành hướng dẫn trên camera trước.", Toast.LENGTH_SHORT).show();
            return;
        }

        File outputFile = new File(getCacheDir(),
                "ekyc-face-" + System.currentTimeMillis() + ".jpg");
        ImageCapture.OutputFileOptions outputOptions =
                new ImageCapture.OutputFileOptions.Builder(outputFile).build();

        btnCapture.setEnabled(false);
        imageCapture.takePicture(outputOptions, ContextCompat.getMainExecutor(this),
                new ImageCapture.OnImageSavedCallback() {
                    @Override
                    public void onImageSaved(@NonNull ImageCapture.OutputFileResults outputFileResults) {
                        if (isFinishing() || isDestroyed()) {
                            outputFile.delete();
                            return;
                        }
                        capturedImageFile = outputFile;
                        tvDetectionStatus.setText(
                                "Ảnh đã được chụp. Đang xử lý khuôn mặt..."
                        );
                        tvChallengeResult.setText("Chuỗi thao tác camera đã hoàn thành.");
                        tvIdentityResult.setText(transactionAuthorizationMode
                                ? "Kiểm tra khuôn mặt demo hoàn tất; danh tính chưa được xác minh."
                                : "Đang xử lý ảnh khuôn mặt...");

                        if (officerRegistrationMode) {
                            processAndSaveFaceImage(outputFile);
                        } else if (transactionAuthorizationMode || loginMode) {
                            Intent result = new Intent();
                            result.putExtra(EXTRA_FACE_VERIFIED, true);
                            result.putExtra(EXTRA_FACE_CHECKED_AT, System.currentTimeMillis());
                            result.putExtra(EXTRA_FACE_CHALLENGE_PASSED, true);
                            if (targetCustomerUid != null) {
                                result.putExtra(EXTRA_TARGET_CUSTOMER_UID, targetCustomerUid);
                            }
                            setResult(RESULT_OK, result);
                            Toast.makeText(CustomerEkycFaceActivity.this,
                                    loginMode ? "Xác thực sinh trắc học eKYC thành công!" : "Kiểm tra khuôn mặt demo thành công. Tiếp tục xác nhận giao dịch.",
                                    Toast.LENGTH_LONG).show();
                            finish();
                        } else {
                            Toast.makeText(CustomerEkycFaceActivity.this,
                                    "Đã chụp ảnh tạm thời. Hồ sơ chưa được gửi lên ngân hàng.",
                                    Toast.LENGTH_LONG).show();
                        }
                    }

                    @Override
                    public void onError(@NonNull ImageCaptureException exception) {
                        btnCapture.setEnabled(true);
                        btnCapture.setAlpha(1.0f);
                        Toast.makeText(CustomerEkycFaceActivity.this,
                                "Không thể chụp ảnh: " + safeMessage(exception),
                                Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void processAndSaveFaceImage(File imageFile) {
        if (faceImageProcessor == null || faceFirestoreRepository == null) {
            Toast.makeText(this, "Không thể xử lý ảnh khuôn mặt.", Toast.LENGTH_LONG).show();
            return;
        }

        tvDetectionStatus.setText("Đang phát hiện và cắt khuôn mặt...");
        tvIdentityResult.setText("Đang xử lý ảnh khuôn mặt...");

        faceImageProcessor.process(
                imageFile,
                cameraExecutor,
                ContextCompat.getMainExecutor(this),
                new FaceImageProcessor.Callback() {
                    @Override
                    public void onSuccess(@NonNull FaceImageData faceData) {
                        if (isFinishing() || isDestroyed()) {
                            if (faceData.previewBitmap != null && !faceData.previewBitmap.isRecycled()) {
                                faceData.previewBitmap.recycle();
                            }
                            return;
                        }

                        tvDetectionStatus.setText("Đã xử lý ảnh. Đang lưu vào Firestore...");
                        tvIdentityResult.setText("Đang lưu hồ sơ khuôn mặt...");

                        FirebaseUser currentUser = auth.getCurrentUser();
                        if (currentUser == null) {
                            Toast.makeText(CustomerEkycFaceActivity.this,
                                    "Phiên đăng nhập đã hết hạn.", Toast.LENGTH_LONG).show();
                            return;
                        }

                        String uid = officerRegistrationMode && targetCustomerUid != null
                                ? targetCustomerUid : currentUser.getUid();

                        faceFirestoreRepository.savePendingFace(
                                uid,
                                faceData,
                                "FACE_ONLY_V3_2026-12",
                                unused -> {
                                    if (isFinishing() || isDestroyed()) return;
                                    tvDetectionStatus.setText("Đã lưu hồ sơ khuôn mặt thành công.");
                                    tvIdentityResult.setText("Hồ sơ đang chờ Officer xét duyệt.");
                                    tvChallengeResult.setText("Hoàn tất");

                                    Intent result = new Intent();
                                    result.putExtra(EXTRA_FACE_CHALLENGE_PASSED, challengeState.isReady());
                                    result.putExtra(EXTRA_FACE_CHECKED_AT, System.currentTimeMillis());
                                    preserveCapturedImageForCaller = false;
                                    setResult(RESULT_OK, result);
                                    Toast.makeText(CustomerEkycFaceActivity.this,
                                            "Đã lưu ảnh khuôn mặt vào Firestore. Hồ sơ đang chờ Officer xét duyệt.",
                                            Toast.LENGTH_LONG).show();
                                    finish();
                                },
                                error -> {
                                    if (isFinishing() || isDestroyed()) return;
                                    tvDetectionStatus.setText("Không thể lưu ảnh khuôn mặt: " + safeMessage(error));
                                    tvIdentityResult.setText("Lưu thất bại");
                                    Toast.makeText(CustomerEkycFaceActivity.this,
                                            "Không thể lưu ảnh khuôn mặt: " + safeMessage(error),
                                            Toast.LENGTH_LONG).show();
                                    btnCapture.setEnabled(true);
                                    btnCapture.setAlpha(1.0f);
                                }
                        );
                    }

                    @Override
                    public void onError(@NonNull Exception error) {
                        if (isFinishing() || isDestroyed()) return;
                        tvDetectionStatus.setText("Không xử lý được khuôn mặt: " + safeMessage(error));
                        tvIdentityResult.setText("Xử lý thất bại");
                        Toast.makeText(CustomerEkycFaceActivity.this,
                                "Không xử lý được khuôn mặt: " + safeMessage(error),
                                Toast.LENGTH_LONG).show();
                        btnCapture.setEnabled(true);
                        btnCapture.setAlpha(1.0f);
                    }
                }
        );
    }

    private void resetCaptureAndChallenge() {
        if (capturedImageFile != null && capturedImageFile.exists()) {
            capturedImageFile.delete();
        }
        capturedImageFile = null;
        challengeState.reset();
        lastUiKey = "";
        btnCapture.setEnabled(false);
        btnCapture.setAlpha(0.45f);
        tvDetectionStatus.setText("Đã đặt lại. Hãy căn khuôn mặt vào giữa khung hình.");
        tvChallengeResult.setText("Chưa hoàn thành");
        tvIdentityResult.setText("Chưa đối chiếu CCCD hoặc danh tính");
    }

    private void loadCustomerDisplayName() {
        if (officerRegistrationMode) {
            tvCustomerName.setText(targetCustomerName == null || targetCustomerName.trim().isEmpty()
                    ? "Khách hàng đang được hỗ trợ" : targetCustomerName.trim());
            tvCustomerCccd.setText("Ảnh hỗ trợ hồ sơ • Chưa xác minh danh tính/CCCD");
            return;
        }

        FirebaseUser currentUser = auth.getCurrentUser();
        if (currentUser == null) return;

        FirebaseFirestore.getInstance().collection("users")
                .document(currentUser.getUid())
                .get()
                .addOnSuccessListener(this, (DocumentSnapshot document) -> {
                    if (isFinishing() || isDestroyed()) return;
                    String fullName = document != null && document.exists()
                            ? document.getString("fullName") : null;
                    tvCustomerName.setText(fullName == null || fullName.trim().isEmpty()
                            ? "Khách hàng đang đăng nhập" : fullName.trim());
                    tvCustomerCccd.setText("CCCD: Chưa có dữ liệu xác minh trên hồ sơ");
                })
                .addOnFailureListener(this, error -> {
                    if (!isFinishing() && !isDestroyed()) {
                        tvCustomerName.setText("Khách hàng đang đăng nhập");
                        tvCustomerCccd.setText("CCCD: Chưa có dữ liệu xác minh trên hồ sơ");
                    }
                });
    }

    private String safeMessage(Exception error) {
        return error != null && error.getLocalizedMessage() != null
                ? error.getLocalizedMessage() : "Vui lòng thử lại.";
    }
}
