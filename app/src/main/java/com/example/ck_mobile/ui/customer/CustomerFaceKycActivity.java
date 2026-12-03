package com.example.ck_mobile.ui.customer;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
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
import androidx.camera.video.FallbackStrategy;
import androidx.camera.video.FileOutputOptions;
import androidx.camera.video.Quality;
import androidx.camera.video.QualitySelector;
import androidx.camera.video.Recorder;
import androidx.camera.video.Recording;
import androidx.camera.video.VideoCapture;
import androidx.camera.video.VideoRecordEvent;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;

import com.example.ck_mobile.R;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.repository.FaceFirestoreRepository;
import com.example.ck_mobile.utils.FaceImageData;
import com.example.ck_mobile.utils.FaceImageProcessor;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.functions.FirebaseFunctions;
import com.google.firebase.storage.StorageMetadata;
import com.google.firebase.storage.StorageReference;
import com.google.firebase.storage.UploadTask;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class CustomerFaceKycActivity extends BaseSecureActivity {

    private static final String CONSENT_VERSION = "FACE_ONLY_V2_2026-12";
    private static final String FUNCTIONS_REGION = "asia-southeast1";
    private static final long VIDEO_CAPTURE_MS = 6000L;
    private static final long MAX_VIDEO_BYTES = 10L * 1024L * 1024L;
    private static final long MAX_SELFIE_BYTES = 5L * 1024L * 1024L;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Executor mainExecutor = command -> mainHandler.post(command);

    private FrameLayout cameraFrame;
    private PreviewView previewView;
    private TextView tvStatus;
    private TextView tvAccount;
    private TextView tvCapture;
    private Button btnCapture;
    private Button btnRetake;
    private Button btnSubmit;

    private ProcessCameraProvider cameraProvider;
    private ImageCapture imageCapture;
    private VideoCapture<Recorder> videoCapture;
    private Recording activeRecording;
    private UploadTask activeUpload;

    private File capturedSelfieFile;
    private File capturedVideoFile;
    private File pendingVideoFile;
    private String videoStoragePath;

    private boolean consentAccepted;
    private boolean cameraBound;
    private boolean recording;
    private boolean videoUploaded;
    private boolean faceSaved;
    private boolean submissionInProgress;
    private boolean mediaReady;
    private boolean activityPaused;
    private boolean discardRecordingOnFinalize;

    private FaceImageProcessor faceImageProcessor;
    private FaceFirestoreRepository faceFirestoreRepository;
    private FaceImageData pendingFaceData;
    private ImageView ivCroppedFace;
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
        btnCapture.setOnClickListener(v -> startLivenessVideo());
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

    private void checkExistingKyc(String uid) {
        FirebaseFirestore.getInstance().collection("kyc").document(uid)
                .get()
                .addOnSuccessListener(document -> {
                    if (isFinishing() || isDestroyed()) return;
                    String status = document.exists() ? document.getString("status") : null;
                    String type = document.exists() ? document.getString("type") : null;
                    boolean faceOnly = "FACE_ONLY".equalsIgnoreCase(type);
                    if ("PENDING".equalsIgnoreCase(status) && faceOnly) {
                        new MaterialAlertDialogBuilder(this)
                                .setTitle("Trạng thái xác thực khuôn mặt")
                                .setMessage("Hồ sơ Face Liveness của bạn đang chờ Bank Officer xét duyệt.")
                                .setPositiveButton("Đóng", (dialog, which) -> finish())
                                .setCancelable(false)
                                .show();
                        return;
                    }
                    if ("APPROVED".equalsIgnoreCase(status)) {
                        new MaterialAlertDialogBuilder(this)
                                .setTitle("Trạng thái xác thực khuôn mặt")
                                .setMessage("Hồ sơ xác thực khuôn mặt của bạn đã được duyệt.")
                                .setPositiveButton("Đóng", (dialog, which) -> finish())
                                .setCancelable(false)
                                .show();
                        return;
                    }
                    if ("PENDING".equalsIgnoreCase(status) && !faceOnly) {
                        Toast.makeText(this,
                                "Hồ sơ cũ đang chờ sẽ được thay bằng hồ sơ Face Liveness mới.",
                                Toast.LENGTH_LONG).show();
                    }
                    showConsentDialog();
                })
                .addOnFailureListener(error -> {
                    if (!isFinishing() && !isDestroyed()) {
                        tvStatus.setText("Không kiểm tra được trạng thái hồ sơ. Vui lòng thử lại.");
                        Toast.makeText(this, safeMessage(error), Toast.LENGTH_LONG).show();
                        btnCapture.setEnabled(false);
                    }
                });
    }

    private void showConsentDialog() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        content.setPadding(pad, dp(8), pad, dp(4));

        TextView explanation = new TextView(this);
        explanation.setText(
                "Bạn đồng ý cho TDT Bank xử lý dữ liệu khuôn mặt cho mục đích kiểm tra Face Liveness " +
                "và để Bank Officer xem xét hồ sơ thủ công.\n\n" +
                "• Ứng dụng ghi một video khuôn mặt khoảng 6 giây và tạo ảnh khuôn mặt đã cắt từ selfie.\n" +
                "• Ảnh khuôn mặt đã cắt được nén và lưu dưới dạng Base64 trong Firestore; video được lưu " +
                "trong vùng Firebase Storage riêng tư và gửi tới FPT AI để kiểm tra Liveness.\n" +
                "• Không quét CCCD, không OCR/NFC, không so khớp với ảnh chân dung tham chiếu.\n" +
                "• Kết quả API chỉ hỗ trợ Officer, không tự động xác nhận danh tính.\n" +
                "• Việc lưu trữ, truy cập và xóa dữ liệu thực hiện theo chính sách bảo vệ dữ liệu của ngân hàng."
        );
        explanation.setTextSize(14);
        content.addView(explanation);

        CheckBox consent = new CheckBox(this);
        consent.setText("Tôi đã đọc và đồng ý cho xử lý dữ liệu khuôn mặt theo nội dung trên.");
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
            return;
        }
        requestPermissions(new String[]{Manifest.permission.CAMERA}, 4101);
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

                Recorder recorder = new Recorder.Builder()
                        .setQualitySelector(QualitySelector.from(
                                Quality.HD,
                                FallbackStrategy.higherQualityThan(Quality.HD)
                        ))
                        .build();
                videoCapture = VideoCapture.withOutput(recorder);

                cameraProvider.unbindAll();
                cameraProvider.bindToLifecycle(
                        this,
                        CameraSelector.DEFAULT_FRONT_CAMERA,
                        preview,
                        imageCapture,
                        videoCapture
                );
                cameraBound = true;
                btnCapture.setEnabled(!mediaReady && !submissionInProgress);
                btnRetake.setEnabled(!submissionInProgress);
                btnSubmit.setEnabled(mediaReady && !submissionInProgress);
                tvStatus.setText("Camera trước đã sẵn sàng. Giữ khuôn mặt rõ nét trong khung hình.");
            } catch (Exception error) {
                tvStatus.setText("Không thể mở camera trước. Vui lòng kiểm tra thiết bị và quyền camera.");
                Toast.makeText(this, safeMessage(error), Toast.LENGTH_LONG).show();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void startLivenessVideo() {
        if (!consentAccepted || !cameraBound || videoCapture == null || recording || mediaReady) return;
        if (auth.getCurrentUser() == null) {
            Toast.makeText(this, "Phiên đăng nhập đã hết hạn.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        pendingVideoFile = new File(getCacheDir(), "face-video-" + UUID.randomUUID() + ".mp4");
        FileOutputOptions output = new FileOutputOptions.Builder(pendingVideoFile).build();
        recording = true;
        discardRecordingOnFinalize = false;
        btnCapture.setEnabled(false);
        btnRetake.setEnabled(false);
        tvCapture.setText("Đang ghi video 6 giây. Giữ khuôn mặt trong khung và chuyển động tự nhiên.");
        tvStatus.setText("Đang ghi video xác thực khuôn mặt...");

        try {
            activeRecording = videoCapture.getOutput()
                    .prepareRecording(this, output)
                    .start(ContextCompat.getMainExecutor(this), event -> {
                        if (event instanceof VideoRecordEvent.Start) {
                            tvStatus.setText("Đang ghi video. Vui lòng giữ camera ổn định.");
                        } else if (event instanceof VideoRecordEvent.Finalize) {
                            mainHandler.removeCallbacks(stopRecordingRunnable);
                            activeRecording = null;
                            recording = false;
                            VideoRecordEvent.Finalize finalizeEvent = (VideoRecordEvent.Finalize) event;
                            if (discardRecordingOnFinalize || activityPaused || isFinishing() || isDestroyed()) {
                                deleteFile(pendingVideoFile);
                                pendingVideoFile = null;
                                return;
                            }
                            if (finalizeEvent.hasError()) {
                                deleteFile(pendingVideoFile);
                                pendingVideoFile = null;
                                btnCapture.setEnabled(true);
                                btnRetake.setEnabled(true);
                                tvStatus.setText("Không ghi được video. Hãy thử lại.");
                                Toast.makeText(this, "Lỗi ghi video: " + finalizeEvent.getError(),
                                        Toast.LENGTH_LONG).show();
                                return;
                            }
                            capturedVideoFile = pendingVideoFile;
                            pendingVideoFile = null;
                            if (!validateRecordedVideo(capturedVideoFile)) {
                                deleteFile(capturedVideoFile);
                                capturedVideoFile = null;
                                btnCapture.setEnabled(true);
                                btnRetake.setEnabled(true);
                                tvStatus.setText("Video chưa đạt yêu cầu HD 720p, khoảng 5–6 giây hoặc vượt quá 10 MiB.");
                                return;
                            }
                            captureSelfie();
                        }
                    });
            mainHandler.postDelayed(stopRecordingRunnable, VIDEO_CAPTURE_MS);
        } catch (Exception error) {
            recording = false;
            activeRecording = null;
            btnCapture.setEnabled(true);
            btnRetake.setEnabled(true);
            tvStatus.setText("Không thể bắt đầu ghi video.");
            Toast.makeText(this, safeMessage(error), Toast.LENGTH_LONG).show();
        }
    }

    private final Runnable stopRecordingRunnable = () -> {
        if (activeRecording != null && recording) {
            tvStatus.setText("Đang hoàn tất video...");
            activeRecording.stop();
        }
    };

    private boolean validateRecordedVideo(@Nullable File file) {
        if (file == null || !file.isFile() || file.length() <= 0L
                || file.length() >= MAX_VIDEO_BYTES) return false;

        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(file.getAbsolutePath());
            long duration = Long.parseLong(retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_DURATION));
            int width = Integer.parseInt(retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
            int height = Integer.parseInt(retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
            int longSide = Math.max(width, height);
            int shortSide = Math.min(width, height);
            return duration >= 5000L && duration <= 7000L
                    && longSide >= 1280 && shortSide >= 720;
        } catch (Exception error) {
            return false;
        } finally {
            try {
                retriever.release();
            } catch (Exception ignored) {
            }
        }
    }

    private void captureSelfie() {
        if (imageCapture == null || !cameraBound) {
            handleCaptureError("Camera chưa sẵn sàng để chụp ảnh selfie.");
            return;
        }
        capturedSelfieFile = new File(getCacheDir(), "selfie-" + UUID.randomUUID() + ".jpg");
        ImageCapture.OutputFileOptions output =
                new ImageCapture.OutputFileOptions.Builder(capturedSelfieFile).build();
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
                                || capturedSelfieFile.length() >= MAX_SELFIE_BYTES) {
                            handleCaptureError("Ảnh selfie không hợp lệ. Vui lòng chụp lại.");
                            return;
                        }
                        mediaReady = false;
                        btnCapture.setEnabled(false);
                        btnRetake.setEnabled(true);
                        btnSubmit.setEnabled(false);
                        tvCapture.setText("Đang phát hiện và cắt khuôn mặt...");
                        tvStatus.setText("Đang xử lý ảnh selfie trên thiết bị...");

                        faceImageProcessor.process(
                                capturedSelfieFile,
                                faceExecutor,
                                mainExecutor,
                                new FaceImageProcessor.Callback() {
                                    @Override
                                    public void onSuccess(@NonNull FaceImageData faceData) {
                                        if (isFinishing() || isDestroyed()) {
                                            if (faceData.previewBitmap != null
                                                    && !faceData.previewBitmap.isRecycled()) {
                                                faceData.previewBitmap.recycle();
                                            }
                                            return;
                                        }
                                        pendingFaceData = faceData;
                                        ivCroppedFace.setImageBitmap(faceData.previewBitmap);
                                        mediaReady = true;
                                        btnCapture.setEnabled(false);
                                        btnRetake.setEnabled(true);
                                        btnSubmit.setEnabled(true);
                                        tvCapture.setText("Đã phát hiện và cắt khuôn mặt. Sẵn sàng gửi hồ sơ.");
                                        tvStatus.setText("Ảnh khuôn mặt đã được nén; chưa lưu lên Firestore cho đến khi bạn gửi hồ sơ.");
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
        deleteFile(capturedVideoFile);
        capturedSelfieFile = null;
        capturedVideoFile = null;
        mediaReady = false;
        btnCapture.setEnabled(cameraBound);
        btnRetake.setEnabled(true);
        btnSubmit.setEnabled(false);
        tvStatus.setText(message);
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private void resetCapture() {
        if (recording && activeRecording != null) {
            activeRecording.stop();
        }
        mainHandler.removeCallbacks(stopRecordingRunnable);
        deleteFile(capturedSelfieFile);
        deleteFile(capturedVideoFile);
        deleteFile(pendingVideoFile);
        capturedSelfieFile = null;
        capturedVideoFile = null;
        pendingVideoFile = null;
        videoStoragePath = null;
        faceSaved = false;
        videoUploaded = false;
        mediaReady = false;
        recording = false;
        if (pendingFaceData != null && pendingFaceData.previewBitmap != null
                && !pendingFaceData.previewBitmap.isRecycled()) {
            pendingFaceData.previewBitmap.recycle();
        }
        pendingFaceData = null;
        ivCroppedFace.setImageDrawable(null);
        btnCapture.setEnabled(cameraBound);
        btnRetake.setEnabled(true);
        btnSubmit.setEnabled(false);
        tvCapture.setText("Chưa ghi video hoặc chụp ảnh selfie.");
        tvStatus.setText("Sẵn sàng thực hiện lại Face Liveness.");
    }

    private void submitKyc() {
        if (submissionInProgress || !mediaReady || !consentAccepted || pendingFaceData == null) return;

        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            Toast.makeText(this, "Phiên đăng nhập đã hết hạn.", Toast.LENGTH_LONG).show();
            return;
        }

        if (videoStoragePath == null) {
            String attemptId = UUID.randomUUID().toString().replace("-", "");
            videoStoragePath = "kyc/" + user.getUid() + "/video-" + attemptId + ".mp4";
        }

        submissionInProgress = true;
        btnSubmit.setEnabled(false);
        btnCapture.setEnabled(false);
        btnRetake.setEnabled(false);
        tvStatus.setText("Đang lưu ảnh khuôn mặt vào Firestore...");

        if (!faceSaved) {
            faceFirestoreRepository.saveOwnFace(
                    user.getUid(),
                    pendingFaceData,
                    unused -> {
                        faceSaved = true;
                        // Read back the Firestore copy and render that value,
                        // not only the temporary local preview.
                        faceFirestoreRepository.loadOwnFace(
                                user.getUid(),
                                bitmap -> {
                                    if (isFinishing() || isDestroyed()) return;
                                    if (bitmap != null) {
                                        ivCroppedFace.setImageBitmap(bitmap);
                                        tvStatus.setText("Đã tải lại ảnh khuôn mặt từ Firestore thành công.");
                                    } else {
                                        tvStatus.setText("Ảnh đã ghi nhưng dữ liệu trả về rỗng hoặc không giải mã được.");
                                    }
                                },
                                readError -> {
                                    if (!isFinishing() && !isDestroyed()) {
                                        tvStatus.setText("Ảnh đã lưu; không tải lại được bản xem trước từ Firestore.");
                                    }
                                }
                        );
                        uploadVideo();
                    },
                    error -> submissionFailed(
                            "Không thể lưu ảnh khuôn mặt vào Firestore: " + safeMessage(error)
                    )
            );
        } else if (!videoUploaded) {
            uploadVideo();
        } else {
            callSubmissionFunction();
        }
    }

    private void uploadVideo() {
        if (capturedVideoFile == null || !capturedVideoFile.isFile()) {
            submissionFailed("Không tìm thấy video selfie tạm. Vui lòng thực hiện lại.");
            return;
        }
        StorageMetadata metadata = new StorageMetadata.Builder()
                .setContentType("video/mp4")
                .build();
        StorageReference reference = com.google.firebase.storage.FirebaseStorage.getInstance()
                .getReference().child(videoStoragePath);
        activeUpload = reference.putFile(Uri.fromFile(capturedVideoFile), metadata);
        activeUpload.addOnSuccessListener(snapshot -> {
            activeUpload = null;
            videoUploaded = true;
            callSubmissionFunction();
        }).addOnFailureListener(error -> {
            activeUpload = null;
            // Do not overwrite an already-created KYC object. Confirm whether
            // the previous upload actually completed before reporting failure.
            reference.getMetadata()
                    .addOnSuccessListener(existing -> {
                        if ("video/mp4".equals(existing.getContentType())
                                && existing.getSizeBytes() > 0L
                                && existing.getSizeBytes() < MAX_VIDEO_BYTES) {
                            videoUploaded = true;
                            callSubmissionFunction();
                        } else {
                            submissionFailed("Video đã tồn tại nhưng metadata không hợp lệ.");
                        }
                    })
                    .addOnFailureListener(metadataError ->
                            submissionFailed("Không tải được video selfie: " + safeMessage(error)));
        });
    }

    private void callSubmissionFunction() {
        tvStatus.setText("Đang kiểm tra video bằng FPT AI Face Liveness...");
        Map<String, Object> payload = new HashMap<>();
        payload.put("videoPath", videoStoragePath);
        payload.put("consentVersion", CONSENT_VERSION);
        payload.put("consentAccepted", true);

        FirebaseFunctions.getInstance(FUNCTIONS_REGION)
                .getHttpsCallable("submitCustomerFaceKyc")
                .call(payload)
                .addOnSuccessListener(result -> {
                    submissionInProgress = false;
                    mediaReady = false;
                    deleteFile(capturedSelfieFile);
                    deleteFile(capturedVideoFile);
                    capturedSelfieFile = null;
                    capturedVideoFile = null;
                    tvStatus.setText("Đã gửi hồ sơ. Kết quả Face Liveness và media đang chờ Bank Officer xem xét.");
                    tvCapture.setText("Hồ sơ đã được gửi thành công.");
                    new MaterialAlertDialogBuilder(this)
                            .setTitle("Gửi hồ sơ thành công")
                            .setMessage("Hồ sơ xác thực khuôn mặt đã được chuyển đến Bank Officer. Bạn sẽ nhận thông báo sau khi có kết quả.")
                            .setPositiveButton("Hoàn tất", (dialog, which) -> finish())
                            .setCancelable(false)
                            .show();
                })
                .addOnFailureListener(error -> {
                    String message = safeMessage(error);
                    submissionFailed("Không thể gửi hồ sơ: " + message +
                            (faceSaved && videoUploaded
                                    ? "\nẢnh khuôn mặt đã lưu trong Firestore và video đã tải lên; lần thử lại sẽ tái sử dụng dữ liệu."
                                    : ""));
                });
    }

    private void submissionFailed(String message) {
        submissionInProgress = false;
        btnSubmit.setEnabled(mediaReady);
        btnCapture.setEnabled(cameraBound && !mediaReady);
        btnRetake.setEnabled(true);
        tvStatus.setText(message);
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void deleteFile(@Nullable File file) {
        if (file != null && file.exists()) {
            // Only files created by this Activity in the app's private cache are deleted.
            try {
                String root = getCacheDir().getCanonicalPath() + File.separator;
                String path = file.getCanonicalPath();
                if (path.startsWith(root)) file.delete();
            } catch (Exception ignored) {
            }
        }
    }

    private String safeMessage(Exception error) {
        String message = error == null ? null : error.getLocalizedMessage();
        return message == null || message.trim().isEmpty()
                ? "Vui lòng thử lại." : message;
    }

    @Override
    protected void onResume() {
        super.onResume();
        activityPaused = false;
        if (consentAccepted && !cameraBound && !isFinishing()) startCamera();
    }

    @Override
    protected void onPause() {
        activityPaused = true;
        mainHandler.removeCallbacks(stopRecordingRunnable);
        if (activeRecording != null && recording) {
            discardRecordingOnFinalize = true;
            activeRecording.stop();
        }
        if (cameraProvider != null) cameraProvider.unbindAll();
        cameraBound = false;
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        activityPaused = true;
        mainHandler.removeCallbacks(stopRecordingRunnable);
        if (activeRecording != null) {
            discardRecordingOnFinalize = true;
            activeRecording.stop();
        }
        if (activeUpload != null && activeUpload.isInProgress()) activeUpload.cancel();
        if (faceImageProcessor != null) faceImageProcessor.close();
        faceExecutor.shutdownNow();
        deleteFile(capturedSelfieFile);
        deleteFile(capturedVideoFile);
        deleteFile(pendingVideoFile);
        if (cameraProvider != null) cameraProvider.unbindAll();
        super.onDestroy();
    }
}
