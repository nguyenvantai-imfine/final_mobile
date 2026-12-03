package com.example.ck_mobile.ui.officer;

import android.os.Bundle;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.example.ck_mobile.R;
import com.example.ck_mobile.repository.FaceFirestoreRepository;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Officer review for Base64 face-image KYC records.
 * No Cloud Functions, Firebase Storage, video or third-party liveness provider.
 */
public class OfficerEkycReviewActivity extends BaseSecureActivity {

    public static final String EXTRA_CUSTOMER_UID = "extra_customer_uid";

    private FirebaseFirestore firestore;
    private String customerUid;
    private String currentStatus = "";
    private boolean decisionInProgress;
    private boolean faceImageLoaded;

    private TextView tvApplicationId;
    private TextView tvApplicant;
    private TextView tvAccountEmail;
    private TextView tvStatus;
    private TextView tvSubmittedAt;
    private TextView tvSelfieStatus;
    private ImageView ivSelfie;
    private TextInputEditText etReviewNote;

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_OFFICER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_officer_ekyc_face_review);
        AuthSessionHelper.applySystemBarInsets(findViewById(android.R.id.content));

        firestore = FirebaseFirestore.getInstance();
        customerUid = getIntent().getStringExtra(EXTRA_CUSTOMER_UID);

        tvApplicationId = findViewById(R.id.tv_face_review_application_id);
        tvApplicant = findViewById(R.id.tv_face_review_applicant);
        tvAccountEmail = findViewById(R.id.tv_face_review_account_email);
        tvStatus = findViewById(R.id.tv_face_review_status);
        tvSubmittedAt = findViewById(R.id.tv_face_review_submitted_at);
        tvSelfieStatus = findViewById(R.id.tv_face_review_selfie_status);
        ivSelfie = findViewById(R.id.iv_face_review_selfie);
        etReviewNote = findViewById(R.id.et_face_review_note);

        findViewById(R.id.btn_face_review_back).setOnClickListener(v -> finish());
        findViewById(R.id.btn_face_review_approve).setOnClickListener(v -> confirmDecision(
                FaceFirestoreRepository.STATUS_APPROVED));
        findViewById(R.id.btn_face_review_reject).setOnClickListener(v -> confirmDecision(
                FaceFirestoreRepository.STATUS_REJECTED));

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
        setText(tvSelfieStatus, "Đang tải ảnh khuôn mặt từ Firestore...");
        findViewById(R.id.btn_face_review_approve).setEnabled(false);
        findViewById(R.id.btn_face_review_reject).setEnabled(false);

        // The previous layout included video and FPT result widgets. Hide them
        // defensively until the compact still-image-only layout is applied.
        int[] legacyIds = {
                R.id.vv_face_review_video,
                R.id.tv_face_review_video_status,
                R.id.tv_face_review_provider,
                R.id.tv_face_review_liveness,
                R.id.tv_face_review_spoof,
                R.id.tv_face_review_deepfake,
                R.id.tv_face_review_needs_review,
                R.id.tv_face_review_api_message,
                R.id.tv_face_review_api_warning
        };
        for (int id : legacyIds) {
            android.view.View legacy = findViewById(id);
            if (legacy != null) legacy.setVisibility(android.view.View.GONE);
        }
    }

    private void loadSelectedCustomer() {
        if (customerUid != null && !customerUid.trim().isEmpty()) {
            loadProfile(customerUid);
            return;
        }

        tvStatus.setText("Đang tìm hồ sơ chờ Officer xét duyệt...");
        firestore.collection(FaceFirestoreRepository.COLLECTION)
                .whereEqualTo("kycStatus", FaceFirestoreRepository.STATUS_PENDING_REVIEW)
                .limit(1)
                .get()
                .addOnSuccessListener(this, snapshot -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (snapshot == null || snapshot.isEmpty()) {
                        setText(tvStatus, "Không có hồ sơ khuôn mặt đang chờ duyệt.");
                        setText(tvApplicant, "Danh sách hiện không có hồ sơ PENDING_REVIEW.");
                        return;
                    }
                    customerUid = snapshot.getDocuments().get(0).getId();
                    loadProfile(customerUid);
                })
                .addOnFailureListener(this, error -> showLoadFailure(
                        "Không thể tải hàng chờ eKYC: " + safeMessage(error)));
    }

    private void loadProfile(String uid) {
        firestore.collection("users").document(uid).get()
                .addOnSuccessListener(this, profile -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (profile == null || !profile.exists()
                            || !"CUSTOMER".equalsIgnoreCase(profile.getString("role"))) {
                        setText(tvStatus, "Không tìm thấy hồ sơ Customer hợp lệ.");
                        return;
                    }

                    setText(tvApplicant, safe(profile.getString("fullName"), "Chưa cập nhật tên"));
                    String email = safe(profile.getString("email"), "Chưa có email");
                    setText(tvAccountEmail, "Email tài khoản: " + email);
                    setText(tvApplicationId,
                            "Mã hồ sơ: " + uid.substring(Math.max(0, uid.length() - 8)));

                    firestore.collection(FaceFirestoreRepository.COLLECTION).document(uid).get()
                            .addOnSuccessListener(this, biometric -> bindBiometricRecord(biometric))
                            .addOnFailureListener(this, error -> showLoadFailure(
                                    "Không thể tải hồ sơ khuôn mặt: " + safeMessage(error)));
                })
                .addOnFailureListener(this, error ->
                        showLoadFailure("Không thể tải hồ sơ Customer: " + safeMessage(error)));
    }

    private void bindBiometricRecord(DocumentSnapshot document) {
        if (isFinishing() || isDestroyed()) return;
        if (document == null || !document.exists()) {
            currentStatus = "";
            setText(tvStatus, "Customer chưa gửi ảnh khuôn mặt.");
            setText(tvSelfieStatus, "Không có ảnh trong biometric_faces.");
            updateDecisionButtons();
            return;
        }

        currentStatus = safe(document.getString("kycStatus"), "UNKNOWN");
        setText(tvStatus, statusLabel(currentStatus));
        Object submittedAt = document.get("submittedAt");
        if (submittedAt == null) submittedAt = document.get("updatedAt");
        setText(tvSubmittedAt, "Thời gian gửi: " + formatDate(submittedAt));

        String base64 = document.getString("faceBase64");
        android.graphics.Bitmap bitmap = FaceFirestoreRepository.decodeFaceBase64(base64);
        if (bitmap == null) {
            faceImageLoaded = false;
            ivSelfie.setImageDrawable(null);
            setText(tvSelfieStatus, "Ảnh Base64 bị rỗng, sai định dạng hoặc không giải mã được.");
        } else {
            faceImageLoaded = true;
            ivSelfie.setImageBitmap(bitmap);
            setText(tvSelfieStatus, "Đã tải và giải mã ảnh khuôn mặt từ Cloud Firestore.");
        }
        updateDecisionButtons();
    }

    private void updateDecisionButtons() {
        boolean pending = FaceFirestoreRepository.STATUS_PENDING_REVIEW.equalsIgnoreCase(currentStatus)
                || "PENDING".equalsIgnoreCase(currentStatus);
        boolean enabled = pending && faceImageLoaded && !decisionInProgress;
        findViewById(R.id.btn_face_review_approve).setEnabled(enabled);
        findViewById(R.id.btn_face_review_reject).setEnabled(enabled);
    }

    private void confirmDecision(String decision) {
        if (decisionInProgress || !faceImageLoaded
                || !(FaceFirestoreRepository.STATUS_PENDING_REVIEW.equalsIgnoreCase(currentStatus)
                || "PENDING".equalsIgnoreCase(currentStatus))) {
            return;
        }

        String note = etReviewNote.getText() == null
                ? "" : etReviewNote.getText().toString().trim();
        if (FaceFirestoreRepository.STATUS_REJECTED.equals(decision) && note.length() < 5) {
            etReviewNote.setError("Vui lòng nhập lý do từ chối ít nhất 5 ký tự.");
            etReviewNote.requestFocus();
            return;
        }
        if (note.length() > 500) {
            etReviewNote.setError("Ghi chú tối đa 500 ký tự.");
            etReviewNote.requestFocus();
            return;
        }

        String title = FaceFirestoreRepository.STATUS_APPROVED.equals(decision)
                ? "Phê duyệt hồ sơ?" : "Từ chối hồ sơ?";
        new MaterialAlertDialogBuilder(this)
                .setTitle(title)
                .setMessage(FaceFirestoreRepository.STATUS_APPROVED.equals(decision)
                        ? "Bạn xác nhận phê duyệt ảnh khuôn mặt này?"
                        : "Bạn xác nhận từ chối hồ sơ? Lý do sẽ được lưu trên Firestore.")
                .setNegativeButton("Quay lại", null)
                .setPositiveButton("Xác nhận", (dialog, which) -> sendReviewDecision(decision, note))
                .show();
    }

    private void sendReviewDecision(String decision, String note) {
        if (customerUid == null || FirebaseAuth.getInstance().getCurrentUser() == null) return;
        decisionInProgress = true;
        updateDecisionButtons();

        Map<String, Object> update = new HashMap<>();
        update.put("kycStatus", decision);
        update.put("reviewedBy", FirebaseAuth.getInstance().getCurrentUser().getUid());
        update.put("reviewedAt", FieldValue.serverTimestamp());
        update.put("reviewNote", note);

        firestore.collection(FaceFirestoreRepository.COLLECTION).document(customerUid)
                .update(update)
                .addOnSuccessListener(this, unused -> {
                    if (isFinishing() || isDestroyed()) return;
                    currentStatus = decision;
                    decisionInProgress = false;
                    setText(tvStatus, statusLabel(decision));
                    updateDecisionButtons();
                    Toast.makeText(this,
                            FaceFirestoreRepository.STATUS_APPROVED.equals(decision)
                                    ? "Đã phê duyệt hồ sơ khuôn mặt."
                                    : "Đã từ chối hồ sơ khuôn mặt.",
                            Toast.LENGTH_LONG).show();
                    new MaterialAlertDialogBuilder(this)
                            .setTitle("Đã lưu kết quả xét duyệt")
                            .setMessage("Trạng thái đã được cập nhật trực tiếp vào biometric_faces trên Cloud Firestore.")
                            .setPositiveButton("Đóng", (d, w) -> finish())
                            .show();
                })
                .addOnFailureListener(this, error -> {
                    decisionInProgress = false;
                    updateDecisionButtons();
                    Toast.makeText(this, "Không lưu được quyết định: " + safeMessage(error),
                            Toast.LENGTH_LONG).show();
                });
    }

    private void showLoadFailure(String message) {
        setText(tvStatus, message);
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        updateDecisionButtons();
    }

    private String statusLabel(String status) {
        if (FaceFirestoreRepository.STATUS_PENDING_REVIEW.equalsIgnoreCase(status)
                || "PENDING".equalsIgnoreCase(status)) return "ĐANG CHỜ OFFICER XÉT DUYỆT";
        if (FaceFirestoreRepository.STATUS_APPROVED.equalsIgnoreCase(status)) return "ĐÃ PHÊ DUYỆT";
        if (FaceFirestoreRepository.STATUS_REJECTED.equalsIgnoreCase(status)) return "ĐÃ TỪ CHỐI";
        return "TRẠNG THÁI: " + safe(status, "KHÔNG RÕ");
    }

    private String formatDate(Object value) {
        Date date = value instanceof Timestamp ? ((Timestamp) value).toDate()
                : value instanceof Date ? (Date) value : null;
        return date == null ? "Chưa cập nhật"
                : new SimpleDateFormat("dd/MM/yyyy HH:mm", new Locale("vi", "VN")).format(date);
    }

    private String safe(String value, String fallback) {
        return value == null || value.trim().isEmpty() ? fallback : value.trim();
    }

    private void setText(TextView view, String value) {
        if (view != null) view.setText(value == null || value.trim().isEmpty()
                ? "Chưa cập nhật" : value);
    }

    private String safeMessage(Exception error) {
        String message = error == null ? null : error.getLocalizedMessage();
        return message == null || message.trim().isEmpty() ? "Vui lòng thử lại." : message;
    }
}
