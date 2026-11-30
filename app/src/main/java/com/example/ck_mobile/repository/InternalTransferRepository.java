package com.example.ck_mobile.repository;

import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;

/**
 * Spark-compatible coursework transfer path.
 *
 * The client reads only the sender's own account. It does not read the recipient's
 * private account document; Firestore Rules validate the recipient account and the
 * paired atomic transfer using get()/getAfter(). The destination balance is updated
 * with FieldValue.increment() so the current private balance is not exposed.
 *
 * This is demo-only. The local OTP is not trusted authentication and this repository
 * must never be used for real money or production banking.
 */
public class InternalTransferRepository {

    public interface Callback {
        void onSuccess(Result result);
        void onError(String message);
    }

    public static final class Result {
        private final String transferId;
        private final String senderTransactionId;
        private final String recipientTransactionId;
        private final String sourceAccountNumber;
        private final String recipientAccountNumber;
        private final long amount;
        private final long sourceBalanceBefore;
        private final long sourceBalanceAfter;
        private final String description;

        Result(String transferId, String senderTransactionId, String recipientTransactionId,
               String sourceAccountNumber, String recipientAccountNumber, long amount,
               long sourceBalanceBefore, long sourceBalanceAfter, String description) {
            this.transferId = transferId;
            this.senderTransactionId = senderTransactionId;
            this.recipientTransactionId = recipientTransactionId;
            this.sourceAccountNumber = sourceAccountNumber;
            this.recipientAccountNumber = recipientAccountNumber;
            this.amount = amount;
            this.sourceBalanceBefore = sourceBalanceBefore;
            this.sourceBalanceAfter = sourceBalanceAfter;
            this.description = description;
        }

        public String getTransferId() { return transferId; }
        public String getSenderTransactionId() { return senderTransactionId; }
        public String getRecipientTransactionId() { return recipientTransactionId; }
        public String getSourceAccountNumber() { return sourceAccountNumber; }
        public String getRecipientAccountNumber() { return recipientAccountNumber; }
        public long getAmount() { return amount; }
        public long getSourceBalanceBefore() { return sourceBalanceBefore; }
        public long getSourceBalanceAfter() { return sourceBalanceAfter; }
        public String getDescription() { return description; }
    }

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    /**
     * Executes one paired demo transfer. transferId must be created before OTP
     * confirmation and reused for this attempt; the fixed ledger IDs prevent a
     * retry from applying a second transfer after an ambiguous network response.
     */
    public void executeDemoInternalTransfer(
            String senderUid,
            String transferId,
            String sourceAccountId,
            String sourceAccountNumber,
            String recipientUid,
            String recipientAccountId,
            String recipientAccountNumber,
            String recipientNameMasked,
            long amount,
            String description,
            boolean faceVerified,
            Callback callback) {

        if (callback == null) return;
        if (isBlank(senderUid) || isBlank(transferId) || isBlank(sourceAccountId)
                || isBlank(recipientUid) || isBlank(recipientAccountId)
                || isBlank(sourceAccountNumber) || isBlank(recipientAccountNumber)) {
            callback.onError("Thiếu thông tin tài khoản chuyển hoặc nhận.");
            return;
        }
        if (!transferId.matches("[A-Za-z0-9_-]{16,80}")) {
            callback.onError("Mã tham chiếu giao dịch không hợp lệ.");
            return;
        }
        if (senderUid.equals(recipientUid) || sourceAccountId.equals(recipientAccountId)) {
            callback.onError("Không thể chuyển tiền cho chính tài khoản của bạn.");
            return;
        }
        if (amount <= 0) {
            callback.onError("Số tiền chuyển phải lớn hơn 0.");
            return;
        }

        final String safeDescription = description == null ? "" : description.trim();
        if (safeDescription.length() > 100) {
            callback.onError("Nội dung chuyển tiền tối đa 100 ký tự.");
            return;
        }

        DocumentReference sourceRef = db.collection("accounts").document(sourceAccountId);
        DocumentReference destinationRef = db.collection("accounts").document(recipientAccountId);
        String outId = transferId + "_OUT";
        String inId = transferId + "_IN";
        DocumentReference outRef = db.collection("transactions").document(outId);
        DocumentReference inRef = db.collection("transactions").document(inId);

        db.runTransaction(transaction -> {
            // Read only the sender's own account. Recipient balance remains private.
            DocumentSnapshot source = transaction.get(sourceRef);
            if (!source.exists()) {
                throw new IllegalStateException("Không tìm thấy tài khoản nguồn.");
            }
            if (!senderUid.equals(source.getString("ownerUid"))
                    || !"CHECKING".equals(source.getString("type"))
                    || !"ACTIVE".equals(source.getString("status"))
                    || !Boolean.TRUE.equals(source.getBoolean("isDemo"))) {
                throw new IllegalStateException("Chỉ tài khoản Checking demo ACTIVE của bạn mới được chuyển tiền.");
            }

            long balanceBefore = readWholeVnd(source.get("balance"), "Số dư tài khoản");
            long holdAmount = readWholeVndOrDefault(source.get("holdAmount"), 0L);
            long availableBefore = readWholeVndOrDefault(
                    source.get("availableBalance"), Math.max(0L, balanceBefore - holdAmount));
            if (amount > availableBefore || amount > balanceBefore) {
                throw new IllegalStateException("Số dư khả dụng không đủ để chuyển tiền.");
            }

            final long balanceAfter;
            final long availableAfter;
            try {
                balanceAfter = Math.subtractExact(balanceBefore, amount);
                availableAfter = Math.subtractExact(availableBefore, amount);
            } catch (ArithmeticException error) {
                throw new IllegalStateException("Số tiền chuyển vượt giới hạn cho phép.");
            }
            if (balanceAfter < 0 || availableAfter < 0) {
                throw new IllegalStateException("Số dư khả dụng không đủ.");
            }

            String actualSourceNumber = source.getString("number");
            if (isBlank(actualSourceNumber)) actualSourceNumber = sourceAccountNumber;
            if (!actualSourceNumber.equals(sourceAccountNumber)) {
                throw new IllegalStateException("Tài khoản nguồn đã thay đổi. Vui lòng tải lại.");
            }

            Map<String, Object> sourceChanges = new HashMap<>();
            sourceChanges.put("balance", balanceAfter);
            sourceChanges.put("availableBalance", availableAfter);
            sourceChanges.put("lastTransactionId", outId);
            sourceChanges.put("updatedAt", FieldValue.serverTimestamp());

            Map<String, Object> destinationChanges = new HashMap<>();
            destinationChanges.put("balance", FieldValue.increment(amount));
            destinationChanges.put("availableBalance", FieldValue.increment(amount));
            destinationChanges.put("lastTransactionId", inId);
            destinationChanges.put("updatedAt", FieldValue.serverTimestamp());

            Map<String, Object> senderLedger = ledger(
                    outId, inId, transferId, senderUid, senderUid,
                    sourceAccountId, actualSourceNumber,
                    recipientUid, recipientAccountId, recipientAccountNumber,
                    recipientNameMasked, "TRANSFER_OUT", false, amount,
                    balanceBefore, balanceAfter, availableBefore, availableAfter,
                    safeDescription, faceVerified);

            Map<String, Object> recipientLedger = ledger(
                    inId, outId, transferId, recipientUid, senderUid,
                    recipientAccountId, recipientAccountNumber,
                    senderUid, sourceAccountId, actualSourceNumber,
                    "", "TRANSFER_IN", true, amount,
                    null, null, null, null, safeDescription, faceVerified);

            // Four writes are committed together or not at all.
            transaction.update(sourceRef, sourceChanges);
            transaction.update(destinationRef, destinationChanges);
            transaction.set(outRef, senderLedger);
            transaction.set(inRef, recipientLedger);

            return new Result(transferId, outId, inId, actualSourceNumber,
                    recipientAccountNumber, amount, balanceBefore, balanceAfter, safeDescription);
        }).addOnSuccessListener(callback::onSuccess)
                .addOnFailureListener(error -> callback.onError(readableError(error)));
    }

    private Map<String, Object> ledger(
            String txId, String pairedTxId, String transferId,
            String ownerUid, String actorUid,
            String accountId, String accountNumber,
            String counterpartyUid, String counterpartyAccountId, String counterpartyAccountNumber,
            String counterpartyNameMasked, String type, boolean credit, long amount,
            Long balanceBefore, Long balanceAfter, Long availableBefore, Long availableAfter,
            String description, boolean faceVerified) {

        Map<String, Object> data = new HashMap<>();
        data.put("txId", txId);
        data.put("transferId", transferId);
        data.put("pairedTxId", pairedTxId);
        data.put("ownerUid", ownerUid);
        data.put("actorUid", actorUid);
        data.put("actorRole", "CUSTOMER");
        data.put("initiatedBy", "CUSTOMER");
        data.put("accountId", accountId);
        data.put("accountNumber", accountNumber);
        data.put("counterpartyUid", counterpartyUid);
        data.put("counterpartyAccountId", counterpartyAccountId);
        data.put("counterpartyAccountNumber", counterpartyAccountNumber);
        if (!isBlank(counterpartyNameMasked)) {
            data.put("counterpartyNameMasked", counterpartyNameMasked);
        }
        data.put("idempotencyKey", transferId);
        data.put("type", type);
        data.put("credit", credit);
        data.put("amount", amount);
        data.put("fee", 0L);
        if (balanceBefore != null) data.put("balanceBefore", balanceBefore);
        if (balanceAfter != null) data.put("balanceAfter", balanceAfter);
        if (availableBefore != null) data.put("availableBalanceBefore", availableBefore);
        if (availableAfter != null) data.put("availableBalanceAfter", availableAfter);
        data.put("description", description);
        data.put("status", "SUCCESS");
        data.put("otpVerified", !faceVerified);
        data.put("faceVerified", faceVerified);
        data.put("channel", "TDT_DEMO");
        data.put("createdAt", FieldValue.serverTimestamp());
        data.put("completedAt", FieldValue.serverTimestamp());
        data.put("isDemo", true);
        return data;
    }

    private long readWholeVnd(Object value, String fieldName) {
        if (!(value instanceof Number)) {
            throw new IllegalStateException(fieldName + " không hợp lệ.");
        }
        double raw = ((Number) value).doubleValue();
        long whole = ((Number) value).longValue();
        if (!Double.isFinite(raw) || raw != (double) whole) {
            throw new IllegalStateException(fieldName + " phải là số nguyên VND.");
        }
        return whole;
    }

    private long readWholeVndOrDefault(Object value, long fallback) {
        return value instanceof Number ? readWholeVnd(value, "Số dư khả dụng") : fallback;
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private String readableError(Exception error) {
        String message = error == null ? null : error.getLocalizedMessage();
        if (message == null || message.trim().isEmpty()) {
            return "Không thể thực hiện chuyển tiền. Vui lòng thử lại.";
        }
        if (message.contains("PERMISSION_DENIED") || message.contains("Missing or insufficient permissions")) {
            return "Firestore Rules từ chối giao dịch. Kiểm tra tài khoản demo và phiên bản Rules đã triển khai.";
        }
        return message;
    }
}
