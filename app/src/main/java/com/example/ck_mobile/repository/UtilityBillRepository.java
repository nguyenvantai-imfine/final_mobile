package com.example.ck_mobile.repository;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * T38 demo-only bill lookup and payment.
 *
 * Only pre-seeded, unpaid BILL orders owned by the signed-in Customer are eligible.
 * Payment atomically marks the order PAID, debits that Customer's demo Checking
 * account, and appends one immutable BILL ledger row. This is not a real utility
 * provider integration and must never be used for real-money accounts.
 */
public class UtilityBillRepository {

    public interface LookupCallback {
        void onSuccess(BillRecord bill);
        void onError(String message);
    }

    public interface BillsCallback {
        void onSuccess(List<BillRecord> bills);
        void onError(String message);
    }

    public interface PaymentCallback {
        void onSuccess(PaymentResult result);
        void onError(String message);
    }

    public static class BillRecord {
        public String orderId;
        public String ownerUid;
        public String serviceId;
        public String customerCode;
        public String itemTitle;
        public String providerName;
        public String period;
        public Date dueDate;
        public long total;
        public String customerName;
        public String address;
        public String meterCode;
        public String consumption;
        public String packageName;
    }

    public static class PaymentResult {
        public final String transactionId;
        public final String orderId;
        public final String accountNumber;
        public final long amount;
        public final long balanceAfter;
        public final long availableBalanceAfter;
        public final String description;

        PaymentResult(String transactionId, String orderId, String accountNumber,
                      long amount, long balanceAfter, long availableBalanceAfter, String description) {
            this.transactionId = transactionId;
            this.orderId = orderId;
            this.accountNumber = accountNumber;
            this.amount = amount;
            this.balanceAfter = balanceAfter;
            this.availableBalanceAfter = availableBalanceAfter;
            this.description = description;
        }
    }

    private final FirebaseFirestore db;

    public UtilityBillRepository() {
        db = FirebaseFirestore.getInstance();
    }

    /**
     * Reads only the signed-in user's own orders. Service and status are filtered
     * locally so the query uses the existing ownerUid index and no new index.
     */
    public void findUnpaidBill(String uid, String serviceId, String customerCode,
                               LookupCallback callback) {
        if (callback == null) return;
        if (isBlank(uid) || isBlank(serviceId) || isBlank(customerCode)) {
            callback.onError("Vui lòng nhập mã khách hàng hợp lệ.");
            return;
        }

        db.collection("orders")
                .whereEqualTo("ownerUid", uid)
                .get()
                .addOnSuccessListener(snapshot -> {
                    BillRecord match = null;
                    if (snapshot != null) {
                        for (DocumentSnapshot document : snapshot.getDocuments()) {
                            if (!"BILL".equals(document.getString("type"))
                                    || !Boolean.TRUE.equals(document.getBoolean("isDemo"))
                                    || !serviceId.equals(document.getString("serviceId"))
                                    || !customerCode.trim().equals(document.getString("customerCode"))) {
                                continue;
                            }

                            String status = document.getString("status");
                            if (!"UNPAID".equals(status) && !"PENDING".equals(status)) continue;

                            match = mapBill(document);
                            if (match != null) break;
                        }
                    }

                    if (match == null) {
                        callback.onError("Không tìm thấy hóa đơn demo chưa thanh toán thuộc tài khoản của bạn.");
                    } else {
                        callback.onSuccess(match);
                    }
                })
                .addOnFailureListener(error ->
                        callback.onError(readableError(error)));
    }

    /**
     * Lists all unpaid demo bills for the signed-in customer and selected utility.
     * The query is owner-scoped; service/status filtering is performed locally to
     * avoid requiring additional composite indexes.
     */
    public void findUnpaidBills(String uid, String serviceId, BillsCallback callback) {
        if (callback == null) return;
        if (isBlank(uid) || isBlank(serviceId)) {
            callback.onError("Không xác định được tài khoản hoặc loại hóa đơn.");
            return;
        }

        db.collection("orders")
                .whereEqualTo("ownerUid", uid)
                .get()
                .addOnSuccessListener(snapshot -> {
                    java.util.ArrayList<BillRecord> bills = new java.util.ArrayList<>();
                    if (snapshot != null) {
                        for (DocumentSnapshot document : snapshot.getDocuments()) {
                            if (!"BILL".equals(document.getString("type"))
                                    || !Boolean.TRUE.equals(document.getBoolean("isDemo"))
                                    || !serviceId.equals(document.getString("serviceId"))) {
                                continue;
                            }

                            String status = document.getString("status");
                            if (!"UNPAID".equals(status) && !"PENDING".equals(status)) continue;

                            BillRecord bill = mapBill(document);
                            if (bill != null) bills.add(bill);
                        }
                    }

                    java.util.Collections.sort(bills, (left, right) -> {
                        if (left.dueDate == null && right.dueDate == null) return 0;
                        if (left.dueDate == null) return 1;
                        if (right.dueDate == null) return -1;
                        return left.dueDate.compareTo(right.dueDate);
                    });
                    callback.onSuccess(bills);
                })
                .addOnFailureListener(error -> callback.onError(readableError(error)));
    }

    /**
     * Demo-only atomic payment. Rules independently validate the order/account/
     * transaction pair; the client cannot mutate arbitrary accounts or orders.
     */
    public void payDemoBill(String uid, String accountId, BillRecord bill,
                            PaymentCallback callback) {
        if (callback == null) return;
        if (isBlank(uid) || isBlank(accountId) || bill == null || isBlank(bill.orderId)) {
            callback.onError("Thiếu thông tin hóa đơn hoặc tài khoản thanh toán.");
            return;
        }

        DocumentReference orderRef = db.collection("orders").document(bill.orderId);
        DocumentReference accountRef = db.collection("accounts").document(accountId);
        DocumentReference transactionRef = db.collection("transactions").document();

        db.runTransaction(transaction -> {
            DocumentSnapshot order = transaction.get(orderRef);
            DocumentSnapshot account = transaction.get(accountRef);

            if (!order.exists()
                    || !uid.equals(order.getString("ownerUid"))
                    || !"BILL".equals(order.getString("type"))
                    || !Boolean.TRUE.equals(order.getBoolean("isDemo"))
                    || !bill.serviceId.equals(order.getString("serviceId"))
                    || !bill.customerCode.equals(order.getString("customerCode"))) {
                throw new IllegalStateException("Hóa đơn không hợp lệ hoặc không thuộc tài khoản của bạn.");
            }

            String orderStatus = order.getString("status");
            if (!"UNPAID".equals(orderStatus) && !"PENDING".equals(orderStatus)) {
                throw new IllegalStateException("Hóa đơn đã được thanh toán hoặc không còn khả dụng.");
            }

            long amount = readWholeVnd(order.get("total"), "Tổng tiền hóa đơn");
            if (amount <= 0L || amount != bill.total) {
                throw new IllegalStateException("Số tiền hóa đơn đã thay đổi. Vui lòng tra cứu lại.");
            }

            if (!account.exists()
                    || !uid.equals(account.getString("ownerUid"))
                    || !"CHECKING".equals(account.getString("type"))
                    || !"ACTIVE".equals(account.getString("status"))
                    || !Boolean.TRUE.equals(account.getBoolean("isDemo"))) {
                throw new IllegalStateException("Chỉ tài khoản Checking demo ACTIVE của bạn mới được thanh toán.");
            }

            long balanceBefore = readWholeVnd(account.get("balance"), "Số dư tài khoản");
            long holdAmount = optionalWholeVnd(account.get("holdAmount"), 0L, "Số tiền phong tỏa");
            long availableBefore = account.get("availableBalance") instanceof Number
                    ? readWholeVnd(account.get("availableBalance"), "Số dư khả dụng")
                    : Math.max(0L, balanceBefore - holdAmount);

            if (amount > balanceBefore || amount > availableBefore) {
                throw new IllegalStateException("Số dư khả dụng không đủ để thanh toán hóa đơn.");
            }

            long balanceAfter = Math.subtractExact(balanceBefore, amount);
            long availableAfter = Math.subtractExact(availableBefore, amount);
            String accountNumber = account.getString("number");
            if (isBlank(accountNumber)) accountNumber = accountId;

            String txId = transactionRef.getId();
            String description = "Thanh toán " + safeText(order.getString("itemTitle"), "hóa đơn tiện ích")
                    + " • " + safeText(order.getString("providerName"), "Demo")
                    + " • " + bill.customerCode;
            if (description.length() > 100) description = description.substring(0, 100);

            Map<String, Object> accountChanges = new HashMap<>();
            accountChanges.put("balance", balanceAfter);
            accountChanges.put("availableBalance", availableAfter);
            accountChanges.put("lastTransactionId", txId);
            accountChanges.put("updatedAt", FieldValue.serverTimestamp());

            Map<String, Object> orderChanges = new HashMap<>();
            orderChanges.put("status", "PAID");
            orderChanges.put("transactionId", txId);
            orderChanges.put("paidAt", FieldValue.serverTimestamp());

            Map<String, Object> ledger = new HashMap<>();
            ledger.put("txId", txId);
            ledger.put("ownerUid", uid);
            ledger.put("actorUid", uid);
            ledger.put("actorRole", "CUSTOMER");
            ledger.put("initiatedBy", "CUSTOMER");
            ledger.put("accountId", accountId);
            ledger.put("accountNumber", accountNumber);
            ledger.put("idempotencyKey", txId);
            ledger.put("type", "BILL");
            ledger.put("credit", false);
            ledger.put("amount", amount);
            ledger.put("fee", 0L);
            ledger.put("balanceBefore", balanceBefore);
            ledger.put("balanceAfter", balanceAfter);
            ledger.put("availableBalanceBefore", availableBefore);
            ledger.put("availableBalanceAfter", availableAfter);
            ledger.put("description", description);
            ledger.put("status", "SUCCESS");
            // T38 is intentionally delivered before T36. Utility OTP is added in T36.
            ledger.put("otpVerified", false);
            ledger.put("faceVerified", false);
            ledger.put("channel", "TDT_DEMO");
            ledger.put("orderId", bill.orderId);
            ledger.put("createdAt", FieldValue.serverTimestamp());
            ledger.put("completedAt", FieldValue.serverTimestamp());
            ledger.put("isDemo", true);

            transaction.update(accountRef, accountChanges);
            transaction.update(orderRef, orderChanges);
            transaction.set(transactionRef, ledger);

            return new PaymentResult(txId, bill.orderId, accountNumber,
                    amount, balanceAfter, availableAfter, description);
        }).addOnSuccessListener(callback::onSuccess)
                .addOnFailureListener(error -> callback.onError(readableError(error)));
    }

    /**
     * Completes a demo bill payment only after the app's demo OTP screen succeeds.
     * The expected amount is compared again inside the transaction, then the bill,
     * Checking balance and immutable BILL ledger are updated atomically.
     *
     * The OTP is a local coursework simulation, not production authentication.
     */
    public void payDemoBillAfterOtp(String uid, String accountId, String orderId,
                                    long expectedAmount, PaymentCallback callback) {
        if (callback == null) return;
        if (isBlank(uid) || isBlank(accountId) || isBlank(orderId) || expectedAmount <= 0L) {
            callback.onError("Thiếu thông tin hóa đơn hoặc tài khoản thanh toán.");
            return;
        }

        DocumentReference orderRef = db.collection("orders").document(orderId);
        DocumentReference accountRef = db.collection("accounts").document(accountId);
        DocumentReference transactionRef = db.collection("transactions").document();

        db.runTransaction(transaction -> {
            DocumentSnapshot order = transaction.get(orderRef);
            DocumentSnapshot account = transaction.get(accountRef);

            String serviceId = order.getString("serviceId");
            String customerCode = order.getString("customerCode");
            if (!order.exists()
                    || !uid.equals(order.getString("ownerUid"))
                    || !"BILL".equals(order.getString("type"))
                    || !Boolean.TRUE.equals(order.getBoolean("isDemo"))
                    || !isSupportedBillService(serviceId)
                    || isBlank(customerCode)) {
                throw new IllegalStateException("Hóa đơn không hợp lệ hoặc không thuộc tài khoản của bạn.");
            }

            String orderStatus = order.getString("status");
            if (!"UNPAID".equals(orderStatus) && !"PENDING".equals(orderStatus)) {
                throw new IllegalStateException("Hóa đơn đã được thanh toán hoặc không còn khả dụng.");
            }

            long amount = readWholeVnd(order.get("total"), "Tổng tiền hóa đơn");
            if (amount <= 0L || amount != expectedAmount) {
                throw new IllegalStateException("Số tiền hóa đơn đã thay đổi. Vui lòng tải lại danh sách.");
            }

            if (!account.exists()
                    || !uid.equals(account.getString("ownerUid"))
                    || !"CHECKING".equals(account.getString("type"))
                    || !"ACTIVE".equals(account.getString("status"))
                    || !Boolean.TRUE.equals(account.getBoolean("isDemo"))) {
                throw new IllegalStateException("Chỉ tài khoản Checking demo ACTIVE của bạn mới được thanh toán.");
            }

            long balanceBefore = readWholeVnd(account.get("balance"), "Số dư tài khoản");
            long holdAmount = optionalWholeVnd(account.get("holdAmount"), 0L, "Số tiền phong tỏa");
            long availableBefore = account.get("availableBalance") instanceof Number
                    ? readWholeVnd(account.get("availableBalance"), "Số dư khả dụng")
                    : Math.max(0L, balanceBefore - holdAmount);

            if (amount > balanceBefore || amount > availableBefore) {
                throw new IllegalStateException("Số dư khả dụng không đủ để thanh toán hóa đơn.");
            }

            long balanceAfter = Math.subtractExact(balanceBefore, amount);
            long availableAfter = Math.subtractExact(availableBefore, amount);
            String accountNumber = account.getString("number");
            if (isBlank(accountNumber)) accountNumber = accountId;

            String title = safeText(order.getString("itemTitle"), "hóa đơn tiện ích");
            String provider = safeText(order.getString("providerName"), "Demo");
            String description = "Thanh toán " + title + " • " + provider + " • " + customerCode;
            if (description.length() > 100) description = description.substring(0, 100);

            String txId = transactionRef.getId();
            Map<String, Object> accountChanges = new HashMap<>();
            accountChanges.put("balance", balanceAfter);
            accountChanges.put("availableBalance", availableAfter);
            accountChanges.put("lastTransactionId", txId);
            accountChanges.put("updatedAt", FieldValue.serverTimestamp());

            Map<String, Object> orderChanges = new HashMap<>();
            orderChanges.put("status", "PAID");
            orderChanges.put("transactionId", txId);
            orderChanges.put("paidAt", FieldValue.serverTimestamp());

            Map<String, Object> ledger = new HashMap<>();
            ledger.put("txId", txId);
            ledger.put("ownerUid", uid);
            ledger.put("actorUid", uid);
            ledger.put("actorRole", "CUSTOMER");
            ledger.put("initiatedBy", "CUSTOMER");
            ledger.put("accountId", accountId);
            ledger.put("accountNumber", accountNumber);
            ledger.put("idempotencyKey", txId);
            ledger.put("type", "BILL");
            ledger.put("credit", false);
            ledger.put("amount", amount);
            ledger.put("fee", 0L);
            ledger.put("balanceBefore", balanceBefore);
            ledger.put("balanceAfter", balanceAfter);
            ledger.put("availableBalanceBefore", availableBefore);
            ledger.put("availableBalanceAfter", availableAfter);
            ledger.put("description", description);
            ledger.put("status", "SUCCESS");
            ledger.put("otpVerified", true);
            ledger.put("faceVerified", false);
            ledger.put("channel", "TDT_DEMO");
            ledger.put("orderId", orderId);
            ledger.put("createdAt", FieldValue.serverTimestamp());
            ledger.put("completedAt", FieldValue.serverTimestamp());
            ledger.put("isDemo", true);

            transaction.update(accountRef, accountChanges);
            transaction.update(orderRef, orderChanges);
            transaction.set(transactionRef, ledger);

            return new PaymentResult(txId, orderId, accountNumber,
                    amount, balanceAfter, availableAfter, description);
        }).addOnSuccessListener(callback::onSuccess)
                .addOnFailureListener(error -> callback.onError(readableError(error)));
    }

    private boolean isSupportedBillService(String serviceId) {
        return "ELEC_EVNHCMC".equals(serviceId)
                || "WATER_SAWACO".equals(serviceId)
                || "BILL_INTERNET".equals(serviceId)
                || "BILL_TUITION".equals(serviceId)
                || "BILL_TV".equals(serviceId);
    }

    private BillRecord mapBill(DocumentSnapshot document) {
        long total;
        try {
            total = readWholeVnd(document.get("total"), "Tổng tiền hóa đơn");
        } catch (IllegalStateException error) {
            return null;
        }
        if (total <= 0L) return null;

        BillRecord bill = new BillRecord();
        bill.orderId = document.getId();
        bill.ownerUid = document.getString("ownerUid");
        bill.serviceId = document.getString("serviceId");
        bill.customerCode = document.getString("customerCode");
        bill.itemTitle = safeText(document.getString("itemTitle"), "Hóa đơn tiện ích");
        bill.providerName = safeText(document.getString("providerName"), "Nhà cung cấp demo");
        bill.period = safeText(document.getString("period"), "");
        Object rawDueDate = document.get("dueDate");
        if (rawDueDate instanceof Timestamp) {
            bill.dueDate = ((Timestamp) rawDueDate).toDate();
        } else if (rawDueDate instanceof Date) {
            bill.dueDate = (Date) rawDueDate;
        }
        Object rawDetails = document.get("details");
        if (rawDetails instanceof Map<?, ?>) {
            @SuppressWarnings("unchecked")
            Map<String, Object> details = (Map<String, Object>) rawDetails;
            bill.customerName = safeText(asString(details.get("customerName")), "Khách hàng demo");
            bill.address = safeText(asString(details.get("address")),
                    safeText(asString(details.get("serviceAddress")), "TP. Hồ Chí Minh"));
            bill.meterCode = safeText(asString(details.get("meterCode")),
                    safeText(asString(details.get("studentCode")),
                            safeText(asString(details.get("serviceAddress")), "")));
            bill.packageName = safeText(asString(details.get("packageName")), "");
            bill.consumption = safeText(asString(details.get("consumption")),
                    safeText(asString(details.get("semester")),
                            safeText(asString(details.get("packageName")), "")));
        } else {
            bill.customerName = "Khách hàng demo";
            bill.address = "TP. Hồ Chí Minh";
            bill.meterCode = "";
            bill.consumption = "";
            bill.packageName = "";
        }
        bill.total = total;
        return bill;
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

    private long optionalWholeVnd(Object value, long fallback, String fieldName) {
        return value instanceof Number ? readWholeVnd(value, fieldName) : fallback;
    }

    private String asString(Object value) {
        return value instanceof String ? (String) value : "";
    }

    private String safeText(String value, String fallback) {
        return isBlank(value) ? fallback : value.trim();
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private String readableError(Exception error) {
        String message = error == null ? null : error.getMessage();
        return message == null || message.trim().isEmpty()
                ? "Không thể xử lý hóa đơn. Vui lòng thử lại."
                : message;
    }
}
