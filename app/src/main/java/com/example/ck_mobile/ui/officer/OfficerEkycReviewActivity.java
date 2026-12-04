package com.example.ck_mobile.ui.officer;

import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.ck_mobile.R;
import com.example.ck_mobile.repository.FaceFirestoreRepository;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.firestore.WriteBatch;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class OfficerEkycReviewActivity extends BaseSecureActivity {

    public static final String EXTRA_CUSTOMER_UID = "extra_customer_uid";
    private static final String COLLECTION = FaceFirestoreRepository.COLLECTION;

    private static final String FILTER_PENDING = "PENDING_REVIEW";
    private static final String FILTER_APPROVED = "APPROVED";
    private static final String FILTER_REJECTED = "REJECTED";

    private String customerUid;
    private String selectedFilter = FILTER_PENDING;
    private int currentIndex = 0;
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

    private MaterialButton btnFilterPending;
    private MaterialButton btnFilterApproved;
    private MaterialButton btnFilterRejected;
    private MaterialButton btnPrevApp;
    private MaterialButton btnNextApp;
    private TextView tvAppCounterLabel;

    private ListenerRegistration liveFacesListener;
    private final List<DocumentSnapshot> pendingList = new ArrayList<>();
    private final List<DocumentSnapshot> approvedList = new ArrayList<>();
    private final List<DocumentSnapshot> rejectedList = new ArrayList<>();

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

        btnFilterPending = findViewById(R.id.btn_filter_pending);
        btnFilterApproved = findViewById(R.id.btn_filter_approved);
        btnFilterRejected = findViewById(R.id.btn_filter_rejected);
        btnPrevApp = findViewById(R.id.btn_prev_application);
        btnNextApp = findViewById(R.id.btn_next_application);
        tvAppCounterLabel = findViewById(R.id.tv_application_counter_label);

        View video = findViewById(R.id.vv_face_review_video);
        if (video != null) video.setVisibility(View.GONE);
        if (tvVideoStatus != null) {
            tvVideoStatus.setText("Không sử dụng video trong quy trình FACE-ONLY hiện tại.");
        }

        findViewById(R.id.btn_face_review_back).setOnClickListener(v -> finish());
        findViewById(R.id.btn_face_review_approve).setOnClickListener(v -> confirmDecision("APPROVED"));
        findViewById(R.id.btn_face_review_reject).setOnClickListener(v -> confirmDecision("REJECTED"));

        bindFilterEvents();
        setInitialState();
        OfficerNavigation.bind(this);
        startLiveFacesListener();
    }

    private void bindFilterEvents() {
        if (btnFilterPending != null) {
            btnFilterPending.setOnClickListener(v -> selectFilter(FILTER_PENDING));
        }
        if (btnFilterApproved != null) {
            btnFilterApproved.setOnClickListener(v -> selectFilter(FILTER_APPROVED));
        }
        if (btnFilterRejected != null) {
            btnFilterRejected.setOnClickListener(v -> selectFilter(FILTER_REJECTED));
        }
        if (btnPrevApp != null) {
            btnPrevApp.setOnClickListener(v -> navigateRecord(-1));
        }
        if (btnNextApp != null) {
            btnNextApp.setOnClickListener(v -> navigateRecord(1));
        }
    }

    private void selectFilter(String filter) {
        selectedFilter = filter;
        currentIndex = 0;
        updateFilterButtonStyles();
        renderActiveFilter();
    }

    private void navigateRecord(int delta) {
        List<DocumentSnapshot> activeList = getActiveList();
        if (activeList.isEmpty()) return;
        int newIndex = currentIndex + delta;
        if (newIndex >= 0 && newIndex < activeList.size()) {
            currentIndex = newIndex;
            renderActiveFilter();
        }
    }

    private List<DocumentSnapshot> getActiveList() {
        if (FILTER_APPROVED.equals(selectedFilter)) return approvedList;
        if (FILTER_REJECTED.equals(selectedFilter)) return rejectedList;
        return pendingList;
    }

    private void startLiveFacesListener() {
        if (liveFacesListener != null) liveFacesListener.remove();

        liveFacesListener = FirebaseFirestore.getInstance().collection(COLLECTION)
                .addSnapshotListener((querySnapshot, error) -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (error != null) {
                        setText(tvStatus, "Không tải được dữ liệu hồ sơ từ Firestore.");
                        return;
                    }

                    pendingList.clear();
                    approvedList.clear();
                    rejectedList.clear();

                    if (querySnapshot != null && !querySnapshot.isEmpty()) {
                        for (DocumentSnapshot doc : querySnapshot.getDocuments()) {
                            String st = doc.getString("kycStatus");
                            if ("APPROVED".equalsIgnoreCase(st)) {
                                approvedList.add(doc);
                            } else if ("REJECTED".equalsIgnoreCase(st)) {
                                rejectedList.add(doc);
                            } else {
                                pendingList.add(doc);
                            }
                        }
                    }

                    updateFilterButtonTexts();
                    updateFilterButtonStyles();
                    renderActiveFilter();
                });
    }

    private void updateFilterButtonTexts() {
        if (btnFilterPending != null) btnFilterPending.setText("Chờ duyệt (" + pendingList.size() + ")");
        if (btnFilterApproved != null) btnFilterApproved.setText("Đã phê duyệt (" + approvedList.size() + ")");
        if (btnFilterRejected != null) btnFilterRejected.setText("Đã từ chối (" + rejectedList.size() + ")");
    }

    private void updateFilterButtonStyles() {
        setButtonStyle(btnFilterPending, FILTER_PENDING.equals(selectedFilter));
        setButtonStyle(btnFilterApproved, FILTER_APPROVED.equals(selectedFilter));
        setButtonStyle(btnFilterRejected, FILTER_REJECTED.equals(selectedFilter));
    }

    private void setButtonStyle(MaterialButton btn, boolean isSelected) {
        if (btn == null) return;
        if (isSelected) {
            btn.setBackgroundColor(ContextCompat.getColor(this, R.color.tdt_primary));
            btn.setTextColor(ContextCompat.getColor(this, R.color.tdt_on_primary));
            btn.setStrokeWidth(0);
        } else {
            btn.setBackgroundColor(ContextCompat.getColor(this, R.color.tdt_surface_container_lowest));
            btn.setTextColor(ContextCompat.getColor(this, R.color.tdt_text_primary));
            btn.setStrokeColor(ContextCompat.getColorStateList(this, R.color.tdt_outline));
            btn.setStrokeWidth((int) (1 * getResources().getDisplayMetrics().density));
        }
    }

    private void renderActiveFilter() {
        List<DocumentSnapshot> activeList = getActiveList();

        if (activeList.isEmpty()) {
            setInitialState();
            String label = FILTER_APPROVED.equals(selectedFilter) ? "Đã phê duyệt"
                    : FILTER_REJECTED.equals(selectedFilter) ? "Đã từ chối" : "Đang chờ duyệt";
            setText(tvStatus, "Danh sách " + label + " hiện đang trống.");
            setText(tvApplicant, "Không có hồ sơ " + label + ".");
            setText(tvAppCounterLabel, "Hồ sơ 0 / 0 trong danh sách");
            if (ivSelfie != null) ivSelfie.setImageDrawable(null);
            if (btnPrevApp != null) btnPrevApp.setEnabled(false);
            if (btnNextApp != null) btnNextApp.setEnabled(false);
            setDecisionButtonsEnabled(false);
            return;
        }

        if (currentIndex >= activeList.size()) {
            currentIndex = Math.max(0, activeList.size() - 1);
        }

        if (btnPrevApp != null) btnPrevApp.setEnabled(currentIndex > 0);
        if (btnNextApp != null) btnNextApp.setEnabled(currentIndex < activeList.size() - 1);
        if (tvAppCounterLabel != null) {
            tvAppCounterLabel.setText("Hồ sơ " + (currentIndex + 1) + " / " + activeList.size() + " trong danh sách");
        }

        DocumentSnapshot currentDoc = activeList.get(currentIndex);
        customerUid = currentDoc.getId();
        loadProfile(customerUid);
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

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (liveFacesListener != null) {
            liveFacesListener.remove();
            liveFacesListener = null;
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
        reviewDocumentPending = "PENDING_REVIEW".equalsIgnoreCase(status) || "PENDING".equalsIgnoreCase(status);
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
        setText(tvNeedsReview, reviewDocumentPending
                ? "Hồ sơ đang chờ Officer xét duyệt."
                : "Hồ sơ đã " + ("APPROVED".equalsIgnoreCase(status) ? "phê duyệt" : "từ chối"));

        setText(tvApiMessage, "Kích thước ảnh: " + face.getLong("width") + " × "
                + face.getLong("height") + " px");
        setText(tvApiWarning, "SHA-256: " + safeString(face.getString("sha256"), "Không có"));

        if ("REJECTED".equalsIgnoreCase(status) || "APPROVED".equalsIgnoreCase(status)) {
            String note = face.getString("reviewNote");
            if (note != null && etReviewNote != null) etReviewNote.setText(note);
        }

        setDecisionButtonsEnabled(reviewDocumentPending && faceImageLoaded);
    }

    private void setDecisionButtonsEnabled(boolean enabled) {
        View btnApprove = findViewById(R.id.btn_face_review_approve);
        View btnReject = findViewById(R.id.btn_face_review_reject);
        if (btnApprove != null) btnApprove.setEnabled(enabled && !decisionInProgress);
        if (btnReject != null) btnReject.setEnabled(enabled && !decisionInProgress);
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
        batch.set(
                firestore.collection("kyc").document(customerUid),
                Collections.singletonMap("status", decision),
                SetOptions.merge()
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
        if ("PENDING_REVIEW".equalsIgnoreCase(status) || "PENDING".equalsIgnoreCase(status))
            return "ĐANG CHỜ OFFICER XÉT DUYỆT";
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