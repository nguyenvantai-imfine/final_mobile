package com.example.ck_mobile.repository;

import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Demo-only cash transactions performed by the signed-in Android customer.
 *
 * The OTP is a local UI demo code, not a trusted financial authentication factor.
 * Firestore Rules restrict writes to the customer's own active demo Checking account.
 */
public class CashTransactionRepository {

    public interface Callback {
        void onSuccess(Result result);
        void onError(String message);
    }

    public static class Result {
        private final String transactionId;
        private final String accountNumber;
        private final String type;
        private final long amount;
        private final long balanceBefore;
        private final long balanceAfter;
        private final String description;

        Result(String transactionId, String accountNumber, String type, long amount,
               long balanceBefore, long balanceAfter, String description) {
            this.transactionId = transactionId;
            this.accountNumber = accountNumber;
            this.type = type;
            this.amount = amount;
            this.balanceBefore = balanceBefore;
            this.balanceAfter = balanceAfter;
            this.description = description;
        }

        public String getTransactionId() { return transactionId; }
        public String getAccountNumber() { return accountNumber; }
        public String getType() { return type; }
        public long getAmount() { return amount; }
        public long getBalanceBefore() { return balanceBefore; }
        public long getBalanceAfter() { return balanceAfter; }
        public String getDescription() { return description; }
    }

    private final FirebaseFirestore db;

    public CashTransactionRepository() {
        db = FirebaseFirestore.getInstance();
    }

    /**
     * Atomically updates both account balances and appends the transaction ledger row.
     * This is intentionally restricted to fabricated demo Checking accounts.
     */
    public void executeDemoCashTransaction(String uid, String accountId, String type,
                                           long amount, boolean faceVerified, Callback callback) {
        executeDemoCashTransaction(uid, accountId, type, amount, faceVerified, null, callback);
    }

    /**
     * Optional description lets T35 preserve the selected demo provider in the ledger.
     * Existing T25 callers continue to use the original overload.
     */
    public void executeDemoCashTransaction(String uid, String accountId, String type,
                                           long amount, boolean faceVerified,
                                           String customDescription, Callback callback) {
        if (callback == null) return;
        if (uid == null || uid.trim().isEmpty() ||
                accountId == null || accountId.trim().isEmpty()) {
            callback.onError("Thiếu thông tin khách hàng hoặc tài khoản.");
            return;
        }
        if (!"DEPOSIT".equals(type) && !"WITHDRAW".equals(type)) {
            callback.onError("Loại giao dịch không hợp lệ.");
            return;
        }
        if (amount <= 0) {
            callback.onError("Số tiền phải lớn hơn 0.");
            return;
        }

        DocumentReference accountRef = db.collection("accounts").document(accountId);
        DocumentReference transactionRef = db.collection("transactions").document();
        String idempotencyKey = UUID.randomUUID().toString();

        db.runTransaction(transaction -> {
            DocumentSnapshot account = transaction.get(accountRef);
            if (!account.exists()) {
                throw new IllegalStateException("Không tìm thấy tài khoản.");
            }

            if (!uid.equals(account.getString("ownerUid")) ||
                    !"CHECKING".equals(account.getString("type")) ||
                    !"ACTIVE".equals(account.getString("status"))) {
                throw new IllegalStateException("Chỉ tài khoản Checking ACTIVE của bạn mới được giao dịch.");
            }
            if (!Boolean.TRUE.equals(account.getBoolean("isDemo"))) {
                throw new IllegalStateException("Chức năng này chỉ hỗ trợ tài khoản demo.");
            }

            long balanceBefore = readWholeVnd(account.get("balance"), "Số dư tài khoản");
            long holdAmount = readWholeVndOrDefault(account.get("holdAmount"), 0L);
            long availableBefore = readWholeVndOrDefault(
                    account.get("availableBalance"), Math.max(0L, balanceBefore - holdAmount));

            if ("WITHDRAW".equals(type) && amount > availableBefore) {
                throw new IllegalStateException("Số dư khả dụng không đủ để rút tiền.");
            }

            long delta = "DEPOSIT".equals(type) ? amount : -amount;
            final long balanceAfter;
            final long availableAfter;
            try {
                balanceAfter = Math.addExact(balanceBefore, delta);
                availableAfter = Math.addExact(availableBefore, delta);
            } catch (ArithmeticException error) {
                throw new IllegalStateException("Số tiền giao dịch vượt giới hạn cho phép.");
            }
            if (balanceAfter < 0 || availableAfter < 0) {
                throw new IllegalStateException("Số dư khả dụng không đủ.");
            }

            String accountNumber = account.getString("number");
            if (accountNumber == null) accountNumber = accountId;

            Map<String, Object> accountChanges = new HashMap<>();
            accountChanges.put("balance", balanceAfter);
            accountChanges.put("availableBalance", availableAfter);
            accountChanges.put("lastTransactionId", transactionRef.getId());
            accountChanges.put("updatedAt", FieldValue.serverTimestamp());

            Map<String, Object> ledgerEntry = new HashMap<>();
            ledgerEntry.put("txId", transactionRef.getId());
            ledgerEntry.put("ownerUid", uid);
            ledgerEntry.put("actorUid", uid);
            ledgerEntry.put("actorRole", "CUSTOMER");
            ledgerEntry.put("initiatedBy", "CUSTOMER");
            ledgerEntry.put("accountId", accountId);
            ledgerEntry.put("accountNumber", accountNumber);
            ledgerEntry.put("idempotencyKey", idempotencyKey);
            ledgerEntry.put("type", type);
            ledgerEntry.put("credit", "DEPOSIT".equals(type));
            ledgerEntry.put("amount", amount);
            ledgerEntry.put("fee", 0L);
            ledgerEntry.put("balanceBefore", balanceBefore);
            ledgerEntry.put("balanceAfter", balanceAfter);
            ledgerEntry.put("availableBalanceBefore", availableBefore);
            ledgerEntry.put("availableBalanceAfter", availableAfter);
            String ledgerDescription = "DEPOSIT".equals(type)
                    ? "Nạp tiền demo qua ứng dụng" : "Rút tiền demo qua ứng dụng";
            if ("DEPOSIT".equals(type) && customDescription != null
                    && !customDescription.trim().isEmpty()) {
                String normalizedDescription = customDescription.trim();
                if (normalizedDescription.length() > 100) {
                    throw new IllegalStateException("Mô tả giao dịch vượt giới hạn cho phép.");
                }
                ledgerDescription = normalizedDescription;
            }
            ledgerEntry.put("description", ledgerDescription);
            ledgerEntry.put("status", "SUCCESS");
            ledgerEntry.put("otpVerified", !faceVerified);
            ledgerEntry.put("faceVerified", faceVerified);
            ledgerEntry.put("channel", "TDT_DEMO");
            ledgerEntry.put("createdAt", FieldValue.serverTimestamp());
            ledgerEntry.put("completedAt", FieldValue.serverTimestamp());
            ledgerEntry.put("isDemo", true);

            // Keep the account mutation and immutable ledger append in one atomic write.
            transaction.update(accountRef, accountChanges);
            transaction.set(transactionRef, ledgerEntry);

            return new Result(transactionRef.getId(), accountNumber, type, amount,
                    balanceBefore, balanceAfter, ledgerDescription);
        }).addOnSuccessListener(callback::onSuccess)
                .addOnFailureListener(error -> callback.onError(readableError(error)));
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

    private String readableError(Exception error) {
        String message = error == null ? null : error.getMessage();
        return message == null || message.trim().isEmpty()
                ? "Không thể thực hiện giao dịch. Vui lòng thử lại."
                : message;
    }
}
