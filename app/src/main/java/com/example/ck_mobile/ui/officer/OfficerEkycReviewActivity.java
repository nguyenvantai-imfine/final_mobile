package com.example.ck_mobile.ui.officer;

import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.ck_mobile.R;
import com.example.ck_mobile.repository.FaceFirestoreRepository;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.WriteBatch;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class OfficerEkycReviewActivity extends BaseSecureActivity {

    public static final String EXTRA_CUSTOMER_UID = "extra_customer_uid";
    private static final String COLLECTION = FaceFirestoreRepository.COLLECTION;

    private String customerUid;
    private boolean reviewDocumentPending;
    private boolean faceImageLoaded;
    private boolean decisionInProgress;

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
        etReviewNote = findViewById(R.id.et_face_review_note);

        View video = findViewById(R.id.vv_face_review_video);
        if (video != null) video.setVisibility(View.GONE);
        if (tvVideoStatus != null) {
            tvVideoStatus.setText("Không sử dụng video trong quy trình FACE-ONLY hiện tại.");
        }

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
        setText(tvSelfieStatus, "Đang tải ảnh khuôn mặt từ Firestore...");
        setText(tvProvider, "Xử lý ảnh: ML Kit trên thiết bị");
        setText(tvLiveness, "Xét duyệt: Officer kiểm tra thủ công");
        setText(tvSpoof, "Không có kết quả dịch vụ chống giả mạo bên ngoài.");
        setText(tvDeepfake, "Không gọi FPT AI hoặc dịch vụ deepfake.");
        setText(tvNeedsReview, "Hồ sơ được gửi để Officer xem xét.");
        setText(tvApiMessage, "Nguồn ảnh: biometric_faces/{uid}.faceBase64");
        setText(tvApiWarning, "Ảnh lưu dạng Base64; Base64 không phải mã hóa bảo mật.");
        setDecisionButtonsEnabled(false);
    }

    private ListenerRegistration pendingListener;
    private final List<DocumentSnapshot> pendingFaces = new ArrayList<>();
    private int currentIndex = 0;

    private void loadSelectedCustomer() {
        if (customerUid != null && !customerUid.trim().isEmpty()) {
            loadProfile(customerUid);
            return;
        }
        listenPendingApplications();
    }

    private void listenPendingApplications() {
        if (pendingListener != null) {
            pendingListener.remove();
        }
        pendingListener = FirebaseFirestore.getInstance().collection(COLLECTION)
                .whereEqualTo("kycStatus", "PENDING_REVIEW")
                .addSnapshotListener((querySnapshot, error) -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (error != null) {
                        setText(tvStatus, "Không tải được danh sách hồ sơ khuôn mặt.");
                        return;
                    }
                    pendingFaces.clear();
                    if (querySnapshot != null && !querySnapshot.isEmpty()) {
                        pendingFaces.addAll(querySnapshot.getDocuments());
                    }

                    if (pendingFaces.isEmpty()) {
                        setInitialState();
                        setText(tvStatus, "Không có hồ sơ khuôn mặt nào đang chờ duyệt.");
                        setText(tvApplicant, "Danh sách hiện không có hồ sơ PENDING_REVIEW.");
                        if (ivSelfie != null) ivSelfie.setImageDrawable(null);
                        setDecisionButtonsEnabled(false);
                        return;
                    }

                    if (currentIndex >= pendingFaces.size()) {
                        currentIndex = 0;
                    }

                    DocumentSnapshot currentDoc = pendingFaces.get(currentIndex);
                    customerUid = currentDoc.getId();
                    updateCounterLabel();
                    loadProfile(customerUid);
                });
    }

    private void updateCounterLabel() {
        if (tvNeedsReview != null) {
            tvNeedsReview.setText("Hồ sơ chờ duyệt (" + (currentIndex + 1) + " / " + pendingFaces.size() + ")");
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (pendingListener != null) {
            pendingListener.remove();
            pendingListener = null;
        }
    }

    private void loadProfile(String uid) {
        FirebaseFirestore firestore = FirebaseFirestore.getInstance();
        firestore.collection("users").document(uid).get()
                .addOnSuccessListener(profile -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (!profile.exists()) {
                        setText(tvStatus, "Không tìm thấy hồ sơ khách hàng.");
                        return;
                    }
                    setText(tvApplicant, safeString(profile.getString("fullName"), "Khách hàng"));
                    String email = safeString(profile.getString("email"), "Chưa có email");
                    setText(tvAccountEmail, "Email tài khoản: " + email);
                    setText(tvApplicationId, "Mã hồ sơ: " + uid.substring(Math.max(0, uid.length() - 8)));

                    firestore.collection(COLLECTION).document(uid).get()
                            .addOnSuccessListener(face -> renderFaceRecord(face))
                            .addOnFailureListener(error -> {
                                if (isFinishing() || isDestroyed()) return;
                                setText(tvStatus, "Không thể tải ảnh khuôn mặt từ Firestore.");
                                Toast.makeText(this, safeMessage(error), Toast.LENGTH_LONG).show();
                            });
                })
                .addOnFailureListener(error -> {
                    if (isFinishing() || isDestroyed()) return;
                    setText(tvStatus, "Không tải được hồ sơ khách hàng.");
                    Toast.makeText(this, safeMessage(error), Toast.LENGTH_LONG).show();
                });
    }

    private void renderFaceRecord(@NonNull DocumentSnapshot face) {
        if (isFinishing() || isDestroyed()) return;
        if (!face.exists()) {
            setText(tvStatus, "Khách hàng chưa gửi ảnh khuôn mặt.");
            return;
        }

        String status = face.getString("kycStatus");
        reviewDocumentPending = "PENDING_REVIEW".equalsIgnoreCase(status);
        setText(tvStatus, statusLabel(status));
        Object submitted = face.get("submittedAt") != null
                ? face.get("submittedAt") : face.get("updatedAt");
        setText(tvSubmittedAt, "Thời gian gửi: " + formatDate(submitted));

        String base64 = face.getString("faceBase64");
        Bitmap bitmap = FaceFirestoreRepository.decodeFaceBase64(base64);
        if (bitmap == null) {
            faceImageLoaded = false;
            setText(tvSelfieStatus, "Ảnh Base64 trống, quá lớn hoặc không giải mã được.");
        } else {
            ivSelfie.setImageBitmap(bitmap);
            faceImageLoaded = true;
            setText(tvSelfieStatus, "Đã tải và giải mã ảnh khuôn mặt trực tiếp từ Firestore.");
        }

        setText(tvProvider, "Xử lý ảnh: ML Kit Face Detection trên Android");
        setText(tvLiveness, "Trạng thái xét duyệt: " + statusLabel(status));
        setText(tvSpoof, "Không có điểm chống giả mạo từ bên thứ ba.");
        setText(tvDeepfake, "Không chạy phân tích deepfake từ bên thứ ba.");
        setText(tvNeedsReview, "Officer cần kiểm tra ảnh và đưa ra quyết định.");
        setText(tvApiMessage, "Kích thước ảnh: " + face.getLong("width") + " × "
                + face.getLong("height") + " px");
        setText(tvApiWarning, "SHA-256: " + safeString(face.getString("sha256"), "Không có"));
        if ("REJECTED".equalsIgnoreCase(status)) {
            String note = face.getString("reviewNote");
            if (note != null && etReviewNote != null) etReviewNote.setText(note);
        }
        setDecisionButtonsEnabled(reviewDocumentPending && faceImageLoaded);
    }

    private void setDecisionButtonsEnabled(boolean enabled) {
        findViewById(R.id.btn_face_review_approve).setEnabled(enabled && !decisionInProgress);
        findViewById(R.id.btn_face_review_reject).setEnabled(enabled && !decisionInProgress);
    }

    private void confirmDecision(String decision) {
        if (!reviewDocumentPending || !faceImageLoaded || decisionInProgress
                || customerUid == null || customerUid.trim().isEmpty()) return;

        String note = etReviewNote.getText() == null
                ? "" : etReviewNote.getText().toString().trim();
        if ("REJECTED".equals(decision) && note.length() < 5) {
            etReviewNote.setError("Vui lòng nhập lý do từ chối ít nhất 5 ký tự.");
            etReviewNote.requestFocus();
            return;
        }

        String title = "APPROVED".equals(decision) ? "Phê duyệt hồ sơ?" : "Từ chối hồ sơ?";
        String message = "APPROVED".equals(decision)
                ? "Bạn xác nhận phê duyệt ảnh khuôn mặt này?"
                : "Bạn xác nhận từ chối hồ sơ? Lý do sẽ được lưu cùng hồ sơ.";
        new MaterialAlertDialogBuilder(this)
                .setTitle(title)
                .setMessage(message)
                .setNegativeButton("Quay lại", null)
                .setPositiveButton("Xác nhận", (dialog, which) -> sendReviewDecision(decision, note))
                .show();
    }

    private void sendReviewDecision(@NonNull String decision, @NonNull String note) {
        FirebaseUser officer = auth.getCurrentUser();
        if (officer == null) {
            Toast.makeText(this, "Phiên Officer đã hết hạn.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        decisionInProgress = true;
        setDecisionButtonsEnabled(false);
        FirebaseFirestore firestore = FirebaseFirestore.getInstance();
        WriteBatch batch = firestore.batch();
        batch.update(
                firestore.collection(COLLECTION).document(customerUid),
                "kycStatus", decision,
                "reviewedBy", officer.getUid(),
                "reviewedAt", FieldValue.serverTimestamp(),
                "reviewNote", note,
                "updatedAt", FieldValue.serverTimestamp()
        );
        batch.update(
                firestore.collection("users").document(customerUid),
                "kycStatus", decision,
                "updatedAt", FieldValue.serverTimestamp()
        );
        batch.commit()
                .addOnSuccessListener(unused -> {
                    if (isFinishing() || isDestroyed()) return;
                    decisionInProgress = false;
                    if (etReviewNote != null) etReviewNote.setText("");
                    Toast.makeText(this,
                            "Đã " + ("APPROVED".equals(decision) ? "phê duyệt" : "từ chối")
                                    + " hồ sơ khuôn mặt.",
                            Toast.LENGTH_LONG).show();
                })
                .addOnFailureListener(error -> {
                    decisionInProgress = false;
                    setDecisionButtonsEnabled(reviewDocumentPending && faceImageLoaded);
                    Toast.makeText(this, "Không lưu được quyết định: " + safeMessage(error),
                            Toast.LENGTH_LONG).show();
                });
    }

    private String statusLabel(@Nullable String status) {
        if ("PENDING_REVIEW".equalsIgnoreCase(status)) return "ĐANG CHỜ OFFICER XÉT DUYỆT";
        if ("APPROVED".equalsIgnoreCase(status)) return "ĐÃ PHÊ DUYỆT";
        if ("REJECTED".equalsIgnoreCase(status)) return "ĐÃ TỪ CHỐI";
        return "TRẠNG THÁI: " + safeString(status, "KHÔNG RÕ");
    }

    private String formatDate(@Nullable Object value) {
        Date date = value instanceof Timestamp ? ((Timestamp) value).toDate()
                : value instanceof Date ? (Date) value : null;
        return date == null ? "Chưa cập nhật"
                : new SimpleDateFormat("dd/MM/yyyy HH:mm", new Locale("vi", "VN")).format(date);
    }

    private String safeString(@Nullable String value, @NonNull String fallback) {
        return value == null || value.trim().isEmpty() ? fallback : value.trim();
    }

    private String safeMessage(@Nullable Exception error) {
        String message = error == null ? null : error.getLocalizedMessage();
        return message == null || message.trim().isEmpty() ? "Vui lòng thử lại." : message;
    }

    private void setText(@Nullable TextView view, @NonNull String value) {
        if (view != null) view.setText(value);
    }
}
