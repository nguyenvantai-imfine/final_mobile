package com.example.ck_mobile.repository;

import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;

/**
 * Persists a simulated interbank transfer inside the TDT Bank demo ledger.
 *
 * No external bank is contacted and no beneficiary account is credited. The
 * sender's demo Checking balance and one immutable outgoing ledger row are
 * updated atomically. This must never be used for real-money transactions.
 */
public class InterbankTransferRepository {

    public interface Callback {
        void onSuccess(Result result);
        void onError(String message);
    }

    public static final class Result {
        private final String transactionId;
        private final String sourceAccountNumber;
        private final String bankCode;
        private final String bankName;
        private final String recipientAccountNumber;
        private final long amount;
        private final long fee;
        private final long availableBalanceAfter;
        private final String description;

        Result(String transactionId, String sourceAccountNumber, String bankCode,
               String bankName, String recipientAccountNumber, long amount,
               long fee, long availableBalanceAfter, String description) {
            this.transactionId = transactionId;
            this.sourceAccountNumber = sourceAccountNumber;
            this.bankCode = bankCode;
            this.bankName = bankName;
            this.recipientAccountNumber = recipientAccountNumber;
            this.amount = amount;
            this.fee = fee;
            this.availableBalanceAfter = availableBalanceAfter;
            this.description = description;
        }

        public String getTransactionId() { return transactionId; }
        public String getSourceAccountNumber() { return sourceAccountNumber; }
        public String getBankCode() { return bankCode; }
        public String getBankName() { return bankName; }
        public String getRecipientAccountNumber() { return recipientAccountNumber; }
        public long getAmount() { return amount; }
        public long getFee() { return fee; }
        public long getAvailableBalanceAfter() { return availableBalanceAfter; }
        public String getDescription() { return description; }
    }

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    /**
     * Debits amount + fee from the sender's own demo Checking account and creates
     * its outgoing ledger row in one Firestore transaction. The recipient is an
     * external demo destination, so the app deliberately does not credit a local
     * account or claim that the other bank accepted the payment.
     */
    public void executeDemoInterbankTransfer(
            String uid,
            String transactionId,
            String sourceAccountId,
            String sourceAccountNumber,
            String bankCode,
            String bankName,
            String recipientAccountNumber,
            long amount,
            long fee,
            String description,
            boolean faceVerified,
            Callback callback) {

        if (callback == null) return;
        if (isBlank(uid) || isBlank(transactionId) || isBlank(sourceAccountId)
                || isBlank(sourceAccountNumber)) {
            callback.onError("Thiếu thông tin khách hàng hoặc tài khoản nguồn.");
            return;
        }
        if (!transactionId.matches("[A-Za-z0-9_-]{16,80}")) {
            callback.onError("Mã giao dịch không hợp lệ.");
            return;
        }
        if (isBlank(bankCode) || bankCode.trim().length() > 20
                || isBlank(bankName) || bankName.trim().length() > 80) {
            callback.onError("Thông tin ngân hàng nhận không hợp lệ.");
            return;
        }
        if (isBlank(recipientAccountNumber)
                || !recipientAccountNumber.matches("[0-9]{6,20}")) {
            callback.onError("Số tài khoản nhận phải gồm 6–20 chữ số.");
            return;
        }
        if (amount <= 0L || fee < 0L) {
            callback.onError("Số tiền hoặc phí giao dịch không hợp lệ.");
            return;
        }

        final long totalDebit;
        try {
            totalDebit = Math.addExact(amount, fee);
        } catch (ArithmeticException error) {
            callback.onError("Tổng số tiền giao dịch vượt giới hạn cho phép.");
            return;
        }
        if (totalDebit <= 0L) {
            callback.onError("Tổng số tiền giao dịch không hợp lệ.");
            return;
        }

        final String safeBankCode = bankCode.trim();
        final String safeBankName = bankName.trim();
        final String safeDescription = description == null ? "" : description.trim();
        if (safeDescription.length() > 100) {
            callback.onError("Nội dung chuyển tiền tối đa 100 ký tự.");
            return;
        }

        DocumentReference accountRef = db.collection("accounts").document(sourceAccountId);
        // The ID is created before OTP and reused for this attempt. Firestore Rules
        // permit create-only ledger rows, so a retry cannot overwrite an existing row.
        DocumentReference transactionRef = db.collection("transactions").document(transactionId);

        db.runTransaction(transaction -> {
            DocumentSnapshot source = transaction.get(accountRef);
            if (!source.exists()) {
                throw new IllegalStateException("Không tìm thấy tài khoản nguồn.");
            }

            if (!uid.equals(source.getString("ownerUid"))
                    || !"CHECKING".equals(source.getString("type"))
                    || !"ACTIVE".equals(source.getString("status"))
                    || !Boolean.TRUE.equals(source.getBoolean("isDemo"))) {
                throw new IllegalStateException(
                        "Chỉ tài khoản Checking demo ACTIVE của bạn mới được chuyển tiền.");
            }

            String actualAccountNumber = source.getString("number");
            if (isBlank(actualAccountNumber) || !actualAccountNumber.equals(sourceAccountNumber)) {
                throw new IllegalStateException(
                        "Thông tin tài khoản nguồn đã thay đổi. Vui lòng quay lại và tải lại.");
            }

            long balanceBefore = readWholeVnd(source.get("balance"), "Số dư tài khoản");
            long availableBefore = readWholeVnd(
                    source.get("availableBalance"), "Số dư khả dụng");
            if (totalDebit > balanceBefore || totalDebit > availableBefore) {
                throw new IllegalStateException(
                        "Số dư khả dụng không đủ để thanh toán số tiền chuyển và phí.");
            }

            final long balanceAfter;
            final long availableAfter;
            try {
                balanceAfter = Math.subtractExact(balanceBefore, totalDebit);
                availableAfter = Math.subtractExact(availableBefore, totalDebit);
            } catch (ArithmeticException error) {
                throw new IllegalStateException("Số tiền giao dịch vượt giới hạn cho phép.");
            }
            if (balanceAfter < 0L || availableAfter < 0L) {
                throw new IllegalStateException("Số dư khả dụng không đủ.");
            }

            Map<String, Object> accountChanges = new HashMap<>();
            accountChanges.put("balance", balanceAfter);
            accountChanges.put("availableBalance", availableAfter);
            accountChanges.put("lastTransactionId", transactionId);
            accountChanges.put("updatedAt", FieldValue.serverTimestamp());

            Map<String, Object> ledgerEntry = new HashMap<>();
            ledgerEntry.put("txId", transactionId);
            ledgerEntry.put("ownerUid", uid);
            ledgerEntry.put("actorUid", uid);
            ledgerEntry.put("actorRole", "CUSTOMER");
            ledgerEntry.put("initiatedBy", "CUSTOMER");
            ledgerEntry.put("accountId", sourceAccountId);
            ledgerEntry.put("accountNumber", actualAccountNumber);
            ledgerEntry.put("idempotencyKey", transactionId);
            ledgerEntry.put("type", "INTERBANK_TRANSFER");
            ledgerEntry.put("credit", false);
            ledgerEntry.put("toBankCode", safeBankCode);
            ledgerEntry.put("toBankName", safeBankName);
            ledgerEntry.put("toAccountNumber", recipientAccountNumber);
            ledgerEntry.put("amount", amount);
            ledgerEntry.put("fee", fee);
            ledgerEntry.put("balanceBefore", balanceBefore);
            ledgerEntry.put("balanceAfter", balanceAfter);
            ledgerEntry.put("availableBalanceBefore", availableBefore);
            ledgerEntry.put("availableBalanceAfter", availableAfter);
            ledgerEntry.put("description", safeDescription);
            ledgerEntry.put("status", "SUCCESS");
            ledgerEntry.put("otpVerified", !faceVerified);
            ledgerEntry.put("faceVerified", faceVerified);
            ledgerEntry.put("channel", "TDT_DEMO");
            ledgerEntry.put("createdAt", FieldValue.serverTimestamp());
            ledgerEntry.put("completedAt", FieldValue.serverTimestamp());
            ledgerEntry.put("isDemo", true);

            // The account debit and immutable outgoing ledger row commit together.
            transaction.update(accountRef, accountChanges);
            transaction.set(transactionRef, ledgerEntry);

            return new Result(transactionId, actualAccountNumber, safeBankCode,
                    safeBankName, recipientAccountNumber, amount, fee,
                    availableAfter, safeDescription);
        }).addOnSuccessListener(callback::onSuccess)
                .addOnFailureListener(error -> callback.onError(readableError(error)));
    }

    private long readWholeVnd(Object value, String fieldName) {
        if (!(value instanceof Number)) {
            throw new IllegalStateException(fieldName + " không hợp lệ.");
        }
        double raw = ((Number) value).doubleValue();
        long whole = ((Number) value).longValue();
        if (!Double.isFinite(raw) || raw != (double) whole || whole < 0L) {
            throw new IllegalStateException(fieldName + " phải là số nguyên VND không âm.");
        }
        return whole;
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private String readableError(Exception error) {
        String message = error == null ? null : error.getMessage();
        return message == null || message.trim().isEmpty()
                ? "Không thể thực hiện giao dịch. Vui lòng thử lại."
                : message;
    }
}
