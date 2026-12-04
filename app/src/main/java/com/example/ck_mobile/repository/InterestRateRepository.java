package com.example.ck_mobile.repository;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * T28 demo rate update repository.
 *
 * Each rate change and its immutable audit log are written in one Firestore
 * transaction. Firestore Rules must validate the pair; client-side role checks
 * are never treated as the security boundary.
 */
public final class InterestRateRepository {

    public interface UpdateCallback {
        void onSuccess(String auditLogId);
        void onError(String message);
    }

    private static final int MIN_RATE_BPS = 1;       // 0.01% / year
    private static final int MAX_RATE_BPS = 3000;    // 30.00% / year (demo guardrail)

    private final FirebaseFirestore db;

    public InterestRateRepository() {
        db = FirebaseFirestore.getInstance();
    }

    public void updateSavingRate(String rateId, int newAnnualRateBps,
                                 String reason, UpdateCallback callback) {
        if (callback == null) return;

        if (rateId == null || rateId.trim().isEmpty()) {
            callback.onError("Không xác định được gói tiết kiệm cần cập nhật.");
            return;
        }
        if (newAnnualRateBps < MIN_RATE_BPS || newAnnualRateBps > MAX_RATE_BPS) {
            callback.onError("Lãi suất phải nằm trong khoảng 0,01% đến 30,00%/năm.");
            return;
        }
        String safeReason = reason == null ? "" : reason.trim();
        if (safeReason.length() < 5 || safeReason.length() > 200) {
            callback.onError("Lý do điều chỉnh cần từ 5 đến 200 ký tự để ghi audit log.");
            return;
        }

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || user.getUid() == null) {
            callback.onError("Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.");
            return;
        }
        String actorUid = user.getUid();
        String auditLogId = "AUDIT-RATE-" + UUID.randomUUID().toString().replace("-", "");

        DocumentReference rateRef = db.collection("rates").document(rateId);
        DocumentReference auditRef = db.collection("audit_logs").document(auditLogId);

        db.runTransaction(transaction -> {
            DocumentSnapshot current = transaction.get(rateRef);
            if (current == null || !current.exists()) {
                throw new IllegalArgumentException("Không tìm thấy cấu hình lãi suất.");
            }
            if (!Boolean.TRUE.equals(current.getBoolean("active"))
                    || !Boolean.TRUE.equals(current.getBoolean("isDemo"))
                    || !"SAVING".equalsIgnoreCase(current.getString("productType"))) {
                throw new IllegalArgumentException(
                        "Chỉ được chỉnh sửa gói tiết kiệm demo đang hoạt động.");
            }

            Object storedRate = current.get("annualRateBps");
            if (!(storedRate instanceof Number)) {
                throw new IllegalArgumentException("Cấu hình lãi suất hiện tại không hợp lệ.");
            }
            int oldAnnualRateBps = ((Number) storedRate).intValue();
            if (oldAnnualRateBps == newAnnualRateBps) {
                throw new IllegalArgumentException("Lãi suất mới phải khác mức hiện tại.");
            }

            Map<String, Object> rateUpdate = new HashMap<>();
            rateUpdate.put("annualRateBps", newAnnualRateBps);
            rateUpdate.put("effectiveFrom", FieldValue.serverTimestamp());
            rateUpdate.put("updatedAt", FieldValue.serverTimestamp());
            rateUpdate.put("updatedBy", actorUid);
            rateUpdate.put("lastAuditLogId", auditLogId);

            Map<String, Object> before = new HashMap<>();
            before.put("annualRateBps", oldAnnualRateBps);
            Map<String, Object> after = new HashMap<>();
            after.put("annualRateBps", newAnnualRateBps);

            Map<String, Object> audit = new HashMap<>();
            audit.put("logId", auditLogId);
            audit.put("actorUid", actorUid);
            audit.put("actorRole", "OFFICER");
            audit.put("action", "UPDATE_SAVING_RATE");
            audit.put("targetType", "RATE");
            audit.put("targetId", rateId);
            audit.put("detail", safeReason);
            audit.put("before", before);
            audit.put("after", after);
            audit.put("createdAt", FieldValue.serverTimestamp());
            audit.put("isDemo", true);

            transaction.update(rateRef, rateUpdate);
            transaction.set(auditRef, audit);
            return null;
        }).addOnSuccessListener(unused -> callback.onSuccess(auditLogId))
                .addOnFailureListener(error -> callback.onError(readableError(error)));
    }

    private String readableError(Exception error) {
        if (error instanceof FirebaseFirestoreException
                && ((FirebaseFirestoreException) error).getCode()
                == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
            return "Firestore Rules chưa cho phép cập nhật lãi suất. Hãy kiểm thử và triển khai Rules T28 trước khi thử lại.";
        }
        String message = error == null ? null : error.getMessage();
        if (message == null || message.trim().isEmpty()) {
            return "Không thể cập nhật lãi suất. Vui lòng thử lại.";
        }
        return message;
    }
}
