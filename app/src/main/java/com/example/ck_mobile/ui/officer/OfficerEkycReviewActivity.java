package com.example.ck_mobile.ui.officer;

import android.net.Uri;
import android.os.Bundle;
import android.widget.ImageView;
import android.widget.MediaController;
import android.widget.TextView;
import android.widget.VideoView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.example.ck_mobile.R;
import com.example.ck_mobile.repository.BankDataRepository;
import com.example.ck_mobile.repository.FaceFirestoreRepository;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.functions.FirebaseFunctions;
import com.google.firebase.storage.FirebaseStorage;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class OfficerEkycReviewActivity extends BaseSecureActivity {
    public static final String EXTRA_CUSTOMER_UID = "extra_customer_uid";
    private static final String FUNCTIONS_REGION = "asia-southeast1";

    private BankDataRepository repository;
    private String customerUid;
    private String livenessStatus = "UNKNOWN";

    private TextView tvApplicationId;
    private TextView tvApplicant;
    private TextView tvAccountEmail;
    private TextView tvStatus;
    private TextView tvSubmittedAt;
    private TextView tvSelfieStatus;
    private TextView tvVideoStatus;
    private TextView tvProvider;
    private TextView tvLiveness;
    private TextView tvSpoof;
    private TextView tvDeepfake;
    private TextView tvNeedsReview;
    private TextView tvApiMessage;
    private TextView tvApiWarning;
    private ImageView ivSelfie;
    private VideoView videoView;
    private TextInputEditText etReviewNote;
    private File localSelfieFile;
    private File localVideoFile;
    private boolean decisionInProgress;
    private boolean reviewDocumentPending;
    private boolean selfieLoaded;
    private boolean videoLoaded;

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_OFFICER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_officer_ekyc_face_review);
        AuthSessionHelper.applySystemBarInsets(findViewById(android.R.id.content));
        repository = new BankDataRepository();
        customerUid = getIntent().getStringExtra(EXTRA_CUSTOMER_UID);

        tvApplicationId = findViewById(R.id.tv_face_review_application_id);
        tvApplicant = findViewById(R.id.tv_face_review_applicant);
        tvAccountEmail = findViewById(R.id.tv_face_review_account_email);
        tvStatus = findViewById(R.id.tv_face_review_status);
        tvSubmittedAt = findViewById(R.id.tv_face_review_submitted_at);
        tvSelfieStatus = findViewById(R.id.tv_face_review_selfie_status);
        tvVideoStatus = findViewById(R.id.tv_face_review_video_status);
        tvProvider = findViewById(R.id.tv_face_review_provider);
        tvLiveness = findViewById(R.id.tv_face_review_liveness);
        tvSpoof = findViewById(R.id.tv_face_review_spoof);
        tvDeepfake = findViewById(R.id.tv_face_review_deepfake);
        tvNeedsReview = findViewById(R.id.tv_face_review_needs_review);
        tvApiMessage = findViewById(R.id.tv_face_review_api_message);
        tvApiWarning = findViewById(R.id.tv_face_review_api_warning);
        ivSelfie = findViewById(R.id.iv_face_review_selfie);
        videoView = findViewById(R.id.vv_face_review_video);
        videoView.setOnPreparedListener(player -> {
            if (isFinishing() || isDestroyed()) return;
            setText(tvVideoStatus, "Video đã sẵn sàng. Nhấn Play và xem hết video trước khi xét duyệt.");
        });
        videoView.setOnCompletionListener(player -> {
            if (isFinishing() || isDestroyed()) return;
            videoLoaded = true;
            setText(tvVideoStatus, "Đã phát hết video Face Liveness.");
            updateDecisionButtons();
        });
        videoView.setOnErrorListener((player, what, extra) -> {
            videoLoaded = false;
            setText(tvVideoStatus, "Không phát được video. Officer chưa thể xét duyệt hồ sơ này.");
            updateDecisionButtons();
            return true;
        });
        etReviewNote = findViewById(R.id.et_face_review_note);

        findViewById(R.id.btn_face_review_back).setOnClickListener(v -> finish());
        findViewById(R.id.btn_face_review_approve).setOnClickListener(v -> confirmDecision("APPROVED"));
        findViewById(R.id.btn_face_review_reject).setOnClickListener(v -> confirmDecision("REJECTED"));

        setInitialState();
        OfficerNavigation.bind(this);
        loadSelectedCustomer();
    }

    private void setInitialState() {
        setText(tvApplicationId, "Đang tải hồ sơ...");
        setText(tvApplicant, "Đang tải khách hàng...");
        setText(tvAccountEmail, "Email tài khoản: ...");
        setText(tvStatus, "Đang tải trạng thái...");
        setText(tvSubmittedAt, "Thời gian gửi: ...");
        setText(tvSelfieStatus, "Đang tải ảnh selfie...");
        setText(tvVideoStatus, "Đang tải video...");
        setText(tvProvider, "Nhà cung cấp: ...");
        setText(tvLiveness, "Face Liveness: ...");
        setText(tvSpoof, "Spoof probability: ...");
        setText(tvDeepfake, "Deepfake: ...");
        setText(tvNeedsReview, "Yêu cầu xem xét thủ công: ...");
        setText(tvApiMessage, "Thông điệp API: ...");
        setText(tvApiWarning, "Cảnh báo API: ...");
        findViewById(R.id.btn_face_review_approve).setEnabled(false);
        findViewById(R.id.btn_face_review_reject).setEnabled(false);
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
                setText(tvStatus, "Không có hồ sơ xác thực khuôn mặt đang chờ duyệt.");
                setText(tvApplicant, "Danh sách hiện không có hồ sơ PENDING.");
            }

            @Override
            public void onError(String message) {
                Toast.makeText(OfficerEkycReviewActivity.this, message, Toast.LENGTH_LONG).show();
                setText(tvStatus, "Không tải được danh sách hồ sơ.");
            }
        });
    }

    private void loadProfile(String uid) {
        repository.getProfile(uid, new BankDataRepository.ProfileCallback() {
            @Override
            public void onSuccess(DocumentSnapshot profile, DocumentSnapshot kyc) {
                if (isFinishing() || isDestroyed()) return;
                if (profile == null || !profile.exists()) {
                    setText(tvStatus, "Không tìm thấy hồ sơ khách hàng.");
                    return;
                }

                String name = profile.getString("fullName");
                setText(tvApplicationId, "Mã hồ sơ: " + uid.substring(Math.max(0, uid.length() - 8)));
                setText(tvApplicant, name);
                if (kyc == null || !kyc.exists()) {
                    setText(tvStatus, "Khách hàng chưa có hồ sơ eKYC.");
                    return;
                }

                String status = kyc.getString("status");
                setText(tvAccountEmail, "Email tài khoản: " +
                        safeString(kyc.getString("email"), safeString(profile.getString("email"), "Chưa có email")));
                livenessStatus = safeString(kyc.getString("livenessStatus"), "LEGACY");
                setText(tvStatus, statusLabel(status));
                setText(tvSubmittedAt, "Thời gian gửi: " + formatDate(kyc.get("submittedAt") != null
                        ? kyc.get("submittedAt") : kyc.get("createdAt")));
                setText(tvProvider, "Nhà cung cấp: " +
                        safeString(kyc.getString("provider"), "Chưa có dữ liệu"));
                setText(tvLiveness, "Face Liveness: " + livenessLabel(livenessStatus));

                Double spoofProbability = kyc.getDouble("spoofProbability");
                if (spoofProbability == null) {
                    setText(tvSpoof, "Spoof probability: Nhà cung cấp không trả về");
                } else {
                    setText(tvSpoof, String.format(Locale.US,
                            "Spoof probability: %.4f (xác suất giả mạo, không phải điểm danh tính)",
                            spoofProbability));
                }

                Boolean needsReview = kyc.getBoolean("needsOfficerReview");
                setText(tvNeedsReview, "Nhà cung cấp yêu cầu xem xét thủ công: " +
                        (needsReview == null ? "Không trả về" : needsReview ? "CÓ" : "Không"));

                Boolean deepfake = kyc.getBoolean("isDeepfake");
                setText(tvDeepfake, deepfake == null
                        ? "Deepfake: Nhà cung cấp không trả về"
                        : "Deepfake: " + (deepfake ? "Có cảnh báo" : "Không phát hiện"));

                setText(tvApiMessage, "Thông điệp API: " +
                        safeString(kyc.getString("providerMessage"), "Không có"));
                setText(tvApiWarning, "Cảnh báo API: " +
                        safeString(kyc.getString("providerWarning"), "Không có"));

                boolean faceOnly = "FACE_ONLY".equalsIgnoreCase(kyc.getString("type"));
                reviewDocumentPending = "PENDING".equalsIgnoreCase(status) && faceOnly;
                selfieLoaded = false;
                videoLoaded = false;
                if (!faceOnly) {
                    setText(tvStatus, "Hồ sơ cũ không thuộc luồng FACE_ONLY mới. Khách hàng cần gửi lại hồ sơ.");
                }

                updateDecisionButtons();
                loadPrivateMedia(kyc.getString("selfiePath"), kyc.getString("videoPath"),
                        kyc.getString("faceBase64"));
            }

            @Override
            public void onError(String message) {
                if (!isFinishing() && !isDestroyed()) {
                    setText(tvStatus, "Không thể tải hồ sơ eKYC.");
                    Toast.makeText(OfficerEkycReviewActivity.this, message, Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    private void loadPrivateMedia(
            @Nullable String legacySelfiePath,
            @Nullable String videoPath,
            @Nullable String faceBase64
    ) {
        if (faceBase64 != null && !faceBase64.trim().isEmpty()) {
            android.graphics.Bitmap bitmap =
                    FaceFirestoreRepository.decodeFaceBase64(faceBase64);
            if (bitmap == null) {
                selfieLoaded = false;
                setText(tvSelfieStatus, "Ảnh khuôn mặt trong Firestore bị rỗng hoặc không giải mã được.");
            } else {
                ivSelfie.setImageBitmap(bitmap);
                selfieLoaded = true;
                setText(tvSelfieStatus, "Đã tải ảnh khuôn mặt từ snapshot Base64 trong Cloud Firestore.");
                updateDecisionButtons();
            }
        } else if (legacySelfiePath != null && !legacySelfiePath.trim().isEmpty()) {
            // Backward compatibility for KYC records created before the
            // Firestore Base64 migration. New submissions do not upload selfies.
            localSelfieFile = new File(
                    getCacheDir(), "officer-kyc-selfie-" + customerUid + ".jpg"
            );
            FirebaseStorage.getInstance().getReference().child(legacySelfiePath)
                    .getFile(localSelfieFile)
                    .addOnSuccessListener(task -> {
                        if (isFinishing() || isDestroyed()) return;
                        android.graphics.Bitmap legacyBitmap =
                                android.graphics.BitmapFactory.decodeFile(
                                        localSelfieFile.getAbsolutePath()
                                );
                        if (legacyBitmap == null) {
                            setText(tvSelfieStatus, "Không giải mã được ảnh selfie cũ.");
                        } else {
                            ivSelfie.setImageBitmap(legacyBitmap);
                            selfieLoaded = true;
                            setText(tvSelfieStatus, "Đã tải ảnh selfie từ Storage (hồ sơ cũ).");
                            updateDecisionButtons();
                        }
                    })
                    .addOnFailureListener(error ->
                            setText(tvSelfieStatus,
                                    "Không tải được ảnh selfie cũ: " + safeMessage(error)));
        } else {
            selfieLoaded = false;
            setText(tvSelfieStatus, "Hồ sơ không có ảnh khuôn mặt.");
        }

        if (videoPath == null || videoPath.trim().isEmpty()) {
            setText(tvVideoStatus, "Hồ sơ không có video Face Liveness.");
        } else {
            localVideoFile = new File(
                    getCacheDir(), "officer-kyc-video-" + customerUid + ".mp4"
            );
            FirebaseStorage.getInstance().getReference().child(videoPath)
                    .getFile(localVideoFile)
                    .addOnSuccessListener(task -> {
                        if (isFinishing() || isDestroyed()) return;
                        MediaController controller = new MediaController(this);
                        controller.setAnchorView(videoView);
                        videoView.setMediaController(controller);
                        videoView.setVideoURI(Uri.fromFile(localVideoFile));
                        setText(tvVideoStatus, "Đang chuẩn bị phát video...");
                    })
                    .addOnFailureListener(error ->
                            setText(tvVideoStatus,
                                    "Không tải được video: " + safeMessage(error)));
        }
    }

    private void updateDecisionButtons() {
        boolean enabled = reviewDocumentPending && selfieLoaded && videoLoaded && !decisionInProgress;
        findViewById(R.id.btn_face_review_approve).setEnabled(enabled);
        findViewById(R.id.btn_face_review_reject).setEnabled(enabled);
    }

    private void confirmDecision(String decision) {
        if (!reviewDocumentPending || !selfieLoaded || !videoLoaded
                || decisionInProgress || customerUid == null || customerUid.trim().isEmpty()) return;
        String note = etReviewNote.getText() == null
                ? "" : etReviewNote.getText().toString().trim();

        if ("REJECTED".equals(decision) && note.length() < 5) {
            etReviewNote.setError("Vui lòng nhập lý do từ chối ít nhất 5 ký tự.");
            etReviewNote.requestFocus();
            return;
        }
        if ("APPROVED".equals(decision) && "FAILED".equalsIgnoreCase(livenessStatus)
                && note.length() < 10) {
            etReviewNote.setError("Kết quả Liveness không đạt. Cần ghi rõ lý do phê duyệt ngoại lệ (ít nhất 10 ký tự).");
            etReviewNote.requestFocus();
            return;
        }

        String title = "APPROVED".equals(decision) ? "Phê duyệt hồ sơ?" : "Từ chối hồ sơ?";
        String message = "APPROVED".equals(decision)
                ? "Bạn xác nhận phê duyệt hồ sơ xác thực khuôn mặt này?"
                : "Bạn xác nhận từ chối hồ sơ? Lý do sẽ được lưu vào nhật ký kiểm toán.";
        new MaterialAlertDialogBuilder(this)
                .setTitle(title)
                .setMessage(message)
                .setNegativeButton("Quay lại", null)
                .setPositiveButton("Xác nhận", (dialog, which) -> sendReviewDecision(decision, note))
                .show();
    }

    private void sendReviewDecision(String decision, String note) {
        decisionInProgress = true;
        updateDecisionButtons();

        Map<String, Object> payload = new HashMap<>();
        payload.put("customerUid", customerUid);
        payload.put("decision", decision);
        payload.put("note", note);

        FirebaseFunctions.getInstance(FUNCTIONS_REGION)
                .getHttpsCallable("reviewCustomerKyc")
                .call(payload)
                .addOnSuccessListener(result -> {
                    if (isFinishing() || isDestroyed()) return;
                    Toast.makeText(this,
                            "Đã " + ("APPROVED".equals(decision) ? "phê duyệt" : "từ chối") +
                                    " hồ sơ xác thực khuôn mặt.",
                            Toast.LENGTH_LONG).show();
                    finish();
                })
                .addOnFailureListener(error -> {
                    decisionInProgress = false;
                    updateDecisionButtons();
                    Toast.makeText(this, "Không lưu được quyết định: " + safeMessage(error),
                            Toast.LENGTH_LONG).show();
                });
    }

    private String livenessLabel(String status) {
        if ("PASSED".equalsIgnoreCase(status)) return "PASSED – API nhận diện người thật";
        if ("FAILED".equalsIgnoreCase(status)) return "FAILED – cần Officer xem xét thận trọng";
        if ("UNAVAILABLE".equalsIgnoreCase(status)) return "Không có kết quả từ nhà cung cấp";
        return "Không có kết quả (hồ sơ cũ)";
    }

    private String statusLabel(String status) {
        if ("PENDING".equalsIgnoreCase(status)) return "ĐANG CHỜ OFFICER XÉT DUYỆT";
        if ("APPROVED".equalsIgnoreCase(status)) return "ĐÃ PHÊ DUYỆT";
        if ("REJECTED".equalsIgnoreCase(status)) return "ĐÃ TỪ CHỐI";
        return "TRẠNG THÁI: " + safeString(status, "KHÔNG RÕ");
    }

    private String formatDate(Object value) {
        Date date = value instanceof Timestamp ? ((Timestamp) value).toDate()
                : value instanceof Date ? (Date) value : null;
        return date == null ? "Chưa cập nhật"
                : new SimpleDateFormat("dd/MM/yyyy HH:mm", new Locale("vi", "VN")).format(date);
    }

    private String safeString(String value, String fallback) {
        return value == null || value.trim().isEmpty() ? fallback : value.trim();
    }

    private String safeMessage(Exception error) {
        String message = error == null ? null : error.getLocalizedMessage();
        return message == null || message.trim().isEmpty() ? "Vui lòng thử lại." : message;
    }

    private void setText(TextView view, String value) {
        if (view != null) view.setText(value == null || value.trim().isEmpty()
                ? "Chưa cập nhật" : value);
    }

    @Override
    protected void onDestroy() {
        if (videoView != null) {
            videoView.stopPlayback();
        }
        if (localSelfieFile != null && localSelfieFile.exists()) localSelfieFile.delete();
        if (localVideoFile != null && localVideoFile.exists()) localVideoFile.delete();
        super.onDestroy();
    }
}
