package com.example.ck_mobile.repository;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.ck_mobile.utils.FaceImageData;
import com.google.android.gms.tasks.OnFailureListener;
import com.google.android.gms.tasks.OnSuccessListener;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.WriteBatch;

import java.util.HashMap;
import java.util.Map;

/**
 * Stores one compact face image per customer in Cloud Firestore.
 *
 * The image is evidence for manual Officer review. Face detection does not
 * identify a person and this repository deliberately does not claim liveness
 * or face-match verification.
 */
public class FaceFirestoreRepository {

    public static final String COLLECTION = "biometric_faces";
    public static final String STATUS_PENDING_REVIEW = "PENDING_REVIEW";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_REJECTED = "REJECTED";
    public static final String CONSENT_VERSION = "FACE_ONLY_V3_2026-12";
    public static final int MAX_BASE64_CHARS = 400 * 1024;
    private static final int MAX_JPEG_BYTES = 300 * 1024;

    private final FirebaseFirestore firestore = FirebaseFirestore.getInstance();

    public void submitForOfficerReview(
            @NonNull String uid,
            @NonNull FaceImageData face,
            @NonNull String consentVersion,
            @NonNull OnSuccessListener<Void> onSuccess,
            @NonNull OnFailureListener onFailure
    ) {
        FirebaseUser current = FirebaseAuth.getInstance().getCurrentUser();
        if (current == null || !uid.equals(current.getUid())) {
            onFailure.onFailure(new SecurityException(
                    "Chỉ khách hàng đang đăng nhập mới được gửi ảnh khuôn mặt của chính mình."
            ));
            return;
        }

        if (!isValidFace(face) || !CONSENT_VERSION.equals(consentVersion)) {
            onFailure.onFailure(new IllegalArgumentException(
                    "Dữ liệu khuôn mặt hoặc phiên bản đồng ý không hợp lệ."
            ));
            return;
        }

        Map<String, Object> data = new HashMap<>();
        data.put("userId", uid);
        data.put("faceBase64", face.faceBase64);
        data.put("width", face.width);
        data.put("height", face.height);
        data.put("jpegSizeBytes", face.jpegSizeBytes);
        data.put("sha256", face.sha256);
        data.put("mimeType", "image/jpeg");
        data.put("schemaVersion", 1);
        data.put("consentAccepted", true);
        data.put("consentVersion", consentVersion);
        data.put("consentAcceptedAt", FieldValue.serverTimestamp());
        data.put("kycStatus", STATUS_PENDING_REVIEW);
        data.put("submittedAt", FieldValue.serverTimestamp());
        data.put("updatedAt", FieldValue.serverTimestamp());
        data.put("reviewedBy", null);
        data.put("reviewedAt", null);
        data.put("reviewNote", null);

        // Keep the denormalized user status synchronized in the same atomic write.
        WriteBatch batch = firestore.batch();
        batch.set(firestore.collection(COLLECTION).document(uid), data);
        batch.update(
                firestore.collection("users").document(uid),
                "kycStatus", "PENDING",
                "updatedAt", FieldValue.serverTimestamp()
        );
        batch.commit()
                .addOnSuccessListener(unused -> onSuccess.onSuccess(null))
                .addOnFailureListener(onFailure);
    }

    private boolean isValidFace(@Nullable FaceImageData face) {
        return face != null
                && face.faceBase64 != null
                && !face.faceBase64.isEmpty()
                && face.faceBase64.length() <= MAX_BASE64_CHARS
                && face.width >= 1 && face.width <= 200
                && face.height >= 1 && face.height <= 200
                && face.jpegSizeBytes > 0 && face.jpegSizeBytes <= MAX_JPEG_BYTES
                && face.sha256 != null
                && face.sha256.matches("^[a-f0-9]{64}$");
    }

    public void loadOwnFace(
            @NonNull String uid,
            @NonNull OnSuccessListener<Bitmap> onSuccess,
            @NonNull OnFailureListener onFailure
    ) {
        FirebaseUser current = FirebaseAuth.getInstance().getCurrentUser();
        if (current == null || !uid.equals(current.getUid())) {
            onFailure.onFailure(new SecurityException(
                    "Bạn không có quyền tải ảnh khuôn mặt của tài khoản này."
            ));
            return;
        }

        firestore.collection(COLLECTION)
                .document(uid)
                .get()
                .addOnSuccessListener(document -> {
                    if (!document.exists()) {
                        onSuccess.onSuccess(null);
                        return;
                    }
                    String base64 = document.getString("faceBase64");
                    onSuccess.onSuccess(decodeFaceBase64(base64));
                })
                .addOnFailureListener(onFailure);
    }

    @Nullable
    public static Bitmap decodeFaceBase64(@Nullable String base64) {
        if (base64 == null || base64.isEmpty() || base64.length() > MAX_BASE64_CHARS) {
            return null;
        }
        try {
            byte[] bytes = Base64.decode(base64, Base64.NO_WRAP);
            if (bytes.length < 4
                    || (bytes[0] & 0xff) != 0xff
                    || (bytes[1] & 0xff) != 0xd8
                    || (bytes[2] & 0xff) != 0xff) {
                return null;
            }
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
        } catch (IllegalArgumentException error) {
            return null;
        }
    }
}
