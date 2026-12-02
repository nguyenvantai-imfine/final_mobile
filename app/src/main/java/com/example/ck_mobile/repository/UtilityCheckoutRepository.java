package com.example.ck_mobile.repository;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * T39 demo utility checkout for TOPUP, FLIGHT, HOTEL, MOVIE and SHOP.
 *
 * The catalog item and provider are read from Firestore. An order, immutable
 * category-specific ledger row and Checking debit are committed atomically. No external
 * provider or real-money service is called.
 */
public class UtilityCheckoutRepository {
    public interface CatalogCallback {
        void onSuccess(List<UtilityItem> items);
        void onError(String message);
    }

    public interface PaymentCallback {
        void onSuccess(PaymentResult result);
        void onError(String message);
    }

    public static class UtilityItem {
        public final String id;
        public final String category;
        public final String serviceId;
        public final String providerCode;
        public final String providerName;
        public final String title;
        public final String description;
        public final long priceVnd;
        public final int displayOrder;
        public final Map<String, Object> details;

        UtilityItem(String id, String category, String serviceId, String providerCode,
                    String providerName, String title, String description, long priceVnd,
                    int displayOrder, Map<String, Object> details) {
            this.id = id;
            this.category = category;
            this.serviceId = serviceId;
            this.providerCode = providerCode;
            this.providerName = providerName;
            this.title = title;
            this.description = description;
            this.priceVnd = priceVnd;
            this.displayOrder = displayOrder;
            this.details = details;
        }

        @Override
        public String toString() {
            return "TOPUP".equalsIgnoreCase(category)
                    ? formatVnd(priceVnd)
                    : title + " • " + formatVnd(priceVnd);
        }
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

    public UtilityCheckoutRepository() {
        db = FirebaseFirestore.getInstance();
    }

    /** Reads active demo catalog items. Filtering by category is local to avoid a composite index. */
    public void loadCatalog(String category, CatalogCallback callback) {
        if (callback == null) return;
        if (isBlank(category)) {
            callback.onError("Không xác định được loại tiện ích.");
            return;
        }

        db.collection("utility_catalog")
                .whereEqualTo("active", true)
                .get()
                .addOnSuccessListener(snapshot -> {
                    List<UtilityItem> result = new ArrayList<>();
                    if (snapshot != null) {
                        for (DocumentSnapshot document : snapshot.getDocuments()) {
                            if (!Boolean.TRUE.equals(document.getBoolean("isDemo"))
                                    || !category.equalsIgnoreCase(document.getString("category"))) {
                                continue;
                            }
                            UtilityItem item = mapItem(document);
                            if (item != null) result.add(item);
                        }
                    }
                    Collections.sort(result, Comparator
                            .comparingInt((UtilityItem item) -> item.displayOrder)
                            .thenComparing(item -> item.title.toLowerCase(java.util.Locale.ROOT)));
                    if (result.isEmpty()) {
                        callback.onError("Hiện chưa có lựa chọn đang hoạt động cho tiện ích này.");
                    } else {
                        callback.onSuccess(result);
                    }
                })
                .addOnFailureListener(error -> callback.onError(readableError(error)));
    }

    /**
     * Non-TOPUP demo purchases do not use the TOPUP OTP authorization path.
     */
    public void purchase(String uid, String accountId, UtilityItem item, int quantity,
                         Map<String, Object> details, PaymentCallback callback) {
        if (callback == null) return;
        if (item != null && requiresOtp(item.category)) {
            callback.onError("Dịch vụ này bắt buộc phải xác thực OTP trước khi thanh toán.");
            return;
        }
        purchaseInternal(uid, accountId, item, quantity, details, false, callback);
    }

    /**
     * TOPUP compatibility wrapper. All OTP-gated catalog services use purchaseAfterOtp.
     */
    public void purchaseTopUpAfterOtp(String uid, String accountId, UtilityItem item,
                                      Map<String, Object> details, PaymentCallback callback) {
        if (item == null || !"TOPUP".equals(item.category)) {
            if (callback != null) callback.onError("Sản phẩm không phải dịch vụ nạp tiền điện thoại.");
            return;
        }
        purchaseAfterOtp(uid, accountId, item, 1, details, callback);
    }

    /**
     * Called only after the app's in-app demo OTP challenge succeeds.
     * This is not production OTP proof; a live bank must verify OTP server-side.
     */
    public void purchaseAfterOtp(String uid, String accountId, UtilityItem item, int quantity,
                                 Map<String, Object> details, PaymentCallback callback) {
        if (callback == null) return;
        if (item == null || !requiresOtp(item.category)) {
            callback.onError("Dịch vụ này không thuộc nhóm xác thực OTP.");
            return;
        }
        purchaseInternal(uid, accountId, item, quantity, details, true, callback);
    }

    private boolean requiresOtp(String category) {
        return "TOPUP".equals(category) || "HOTEL".equals(category) || "MOVIE".equals(category);
    }

    private void purchaseInternal(String uid, String accountId, UtilityItem item, int quantity,
                                  Map<String, Object> details, boolean otpVerified,
                                  PaymentCallback callback) {
        if (callback == null) return;
        if (isBlank(uid) || isBlank(accountId) || item == null || details == null) {
            callback.onError("Thiếu thông tin đơn hàng hoặc tài khoản thanh toán.");
            return;
        }
        if (requiresOtp(item.category) != otpVerified) {
            callback.onError("Trạng thái xác thực OTP không hợp lệ cho giao dịch này.");
            return;
        }
        if (!validQuantity(item.category, quantity)) {
            callback.onError("Số lượng không hợp lệ cho tiện ích này.");
            return;
        }
        if ("TOPUP".equals(item.category)) {
            Object rawPhone = details.get("phoneNumber");
            String phoneNumber = rawPhone instanceof String ? ((String) rawPhone).trim() : "";
            if (!phoneNumber.matches("^0[0-9]{9}$")) {
                callback.onError("Số điện thoại phải gồm 10 chữ số và bắt đầu bằng 0.");
                return;
            }
        }

        final long amount;
        try {
            amount = Math.multiplyExact(item.priceVnd, (long) quantity);
        } catch (ArithmeticException error) {
            callback.onError("Tổng tiền vượt giới hạn.");
            return;
        }
        if (item.priceVnd <= 0L || amount <= 0L || amount >= 10000000L) {
            callback.onError("Tổng tiền demo phải nhỏ hơn 10.000.000 đ.");
            return;
        }

        DocumentReference itemRef = db.collection("utility_catalog").document(item.id);
        DocumentReference serviceRef = db.collection("service_catalog").document(item.serviceId);
        DocumentReference accountRef = db.collection("accounts").document(accountId);
        DocumentReference orderRef = db.collection("orders").document();
        DocumentReference transactionRef = db.collection("transactions").document();

        db.runTransaction(transaction -> {
            // All reads happen before writes, as required by Firestore transactions.
            DocumentSnapshot catalog = transaction.get(itemRef);
            DocumentSnapshot service = transaction.get(serviceRef);
            DocumentSnapshot account = transaction.get(accountRef);

            if (!catalog.exists()
                    || !Boolean.TRUE.equals(catalog.getBoolean("active"))
                    || !Boolean.TRUE.equals(catalog.getBoolean("isDemo"))
                    || !item.category.equals(catalog.getString("category"))
                    || !item.serviceId.equals(catalog.getString("serviceId"))
                    || !item.providerCode.equals(catalog.getString("providerCode"))) {
                throw new IllegalStateException("Sản phẩm tiện ích không còn khả dụng. Vui lòng tải lại danh mục.");
            }

            long currentUnitPrice = readWholeVnd(catalog.get("priceVnd"), "Đơn giá");
            if (currentUnitPrice != item.priceVnd) {
                throw new IllegalStateException("Giá dịch vụ đã thay đổi. Vui lòng chọn lại sản phẩm.");
            }

            if (!service.exists()
                    || !Boolean.TRUE.equals(service.getBoolean("active"))
                    || !Boolean.TRUE.equals(service.getBoolean("isDemo"))
                    || !item.category.equals(service.getString("category"))
                    || !item.providerCode.equals(service.getString("providerCode"))) {
                throw new IllegalStateException("Nhà cung cấp hiện không hoạt động.");
            }

            if (!account.exists()
                    || !uid.equals(account.getString("ownerUid"))
                    || !"CHECKING".equals(account.getString("type"))
                    || !"ACTIVE".equals(account.getString("status"))
                    || !Boolean.TRUE.equals(account.getBoolean("isDemo"))) {
                throw new IllegalStateException("Chỉ tài khoản Checking ACTIVE của bạn mới được thanh toán.");
            }

            long balanceBefore = readWholeVnd(account.get("balance"), "Số dư tài khoản");
            long holdAmount = optionalWholeVnd(account.get("holdAmount"), 0L, "Số tiền phong tỏa");
            long availableBefore = account.get("availableBalance") instanceof Number
                    ? readWholeVnd(account.get("availableBalance"), "Số dư khả dụng")
                    : Math.max(0L, balanceBefore - holdAmount);

            if (amount > balanceBefore || amount > availableBefore) {
                throw new IllegalStateException("Số dư khả dụng không đủ để thanh toán.");
            }

            long balanceAfter = Math.subtractExact(balanceBefore, amount);
            long availableAfter = Math.subtractExact(availableBefore, amount);
            String accountNumber = account.getString("number");
            if (isBlank(accountNumber)) accountNumber = accountId;

            String txId = transactionRef.getId();
            String description;
            if ("TOPUP".equals(item.category)) {
                Object rawPhone = details.get("phoneNumber");
                String phoneNumber = rawPhone instanceof String ? ((String) rawPhone).trim() : "";
                description = "Nạp điện thoại " + phoneNumber + " • "
                        + item.providerName + " • " + formatVnd(amount);
            } else {
                description = "Thanh toán " + item.title + " • " + item.providerName;
            }
            if (description.length() > 100) description = description.substring(0, 100);

            Map<String, Object> order = new HashMap<>();
            order.put("ownerUid", uid);
            order.put("serviceId", item.serviceId);
            order.put("providerCode", item.providerCode);
            order.put("type", item.category);
            order.put("itemId", item.id);
            order.put("itemTitle", item.title);
            order.put("providerName", item.providerName);
            order.put("quantity", quantity);
            order.put("unitPrice", currentUnitPrice);
            order.put("total", amount);
            order.put("status", "PAID");
            order.put("transactionId", txId);
            order.put("details", new HashMap<>(details));
            order.put("createdAt", FieldValue.serverTimestamp());
            order.put("paidAt", FieldValue.serverTimestamp());
            order.put("isDemo", true);

            Map<String, Object> accountChanges = new HashMap<>();
            accountChanges.put("balance", balanceAfter);
            accountChanges.put("availableBalance", availableAfter);
            accountChanges.put("lastTransactionId", txId);
            accountChanges.put("updatedAt", FieldValue.serverTimestamp());

            Map<String, Object> ledger = new HashMap<>();
            ledger.put("txId", txId);
            ledger.put("ownerUid", uid);
            ledger.put("actorUid", uid);
            ledger.put("actorRole", "CUSTOMER");
            ledger.put("initiatedBy", "CUSTOMER");
            ledger.put("accountId", accountId);
            ledger.put("accountNumber", accountNumber);
            ledger.put("idempotencyKey", txId);
            ledger.put("type", item.category);
            ledger.put("utilityCategory", item.category);
            ledger.put("credit", false);
            ledger.put("amount", amount);
            ledger.put("fee", 0L);
            ledger.put("balanceBefore", balanceBefore);
            ledger.put("balanceAfter", balanceAfter);
            ledger.put("availableBalanceBefore", availableBefore);
            ledger.put("availableBalanceAfter", availableAfter);
            ledger.put("description", description);
            ledger.put("status", "SUCCESS");
            ledger.put("otpVerified", otpVerified);
            ledger.put("faceVerified", false);
            ledger.put("channel", "TDT_DEMO");
            ledger.put("orderId", orderRef.getId());
            ledger.put("createdAt", FieldValue.serverTimestamp());
            ledger.put("completedAt", FieldValue.serverTimestamp());
            ledger.put("isDemo", true);

            transaction.update(accountRef, accountChanges);
            transaction.set(orderRef, order);
            transaction.set(transactionRef, ledger);

            return new PaymentResult(txId, orderRef.getId(), accountNumber,
                    amount, balanceAfter, availableAfter, description);
        }).addOnSuccessListener(callback::onSuccess)
                .addOnFailureListener(error -> callback.onError(readableError(error)));
    }

    private UtilityItem mapItem(DocumentSnapshot document) {
        String category = document.getString("category");
        String serviceId = document.getString("serviceId");
        String providerCode = document.getString("providerCode");
        String providerName = document.getString("providerName");
        String title = document.getString("title");
        String description = document.getString("description");
        Object rawPrice = document.get("priceVnd");
        if (isBlank(category) || isBlank(serviceId) || isBlank(providerCode)
                || isBlank(providerName) || isBlank(title) || !(rawPrice instanceof Number)) {
            return null;
        }
        long price;
        try {
            price = readWholeVnd(rawPrice, "Đơn giá");
        } catch (IllegalStateException error) {
            return null;
        }
        if (price <= 0L) return null;

        int order = document.getLong("displayOrder") == null
                ? 100 : document.getLong("displayOrder").intValue();
        Map<String, Object> details = document.get("details") instanceof Map
                ? (Map<String, Object>) document.get("details") : Collections.emptyMap();
        return new UtilityItem(document.getId(), category, serviceId, providerCode,
                providerName, title, description == null ? "" : description,
                price, order, details);
    }

    private boolean validQuantity(String category, int quantity) {
        if ("TOPUP".equals(category)) return quantity == 1;
        if ("FLIGHT".equals(category)) return quantity >= 1 && quantity <= 4;
        if ("HOTEL".equals(category)) return quantity >= 1 && quantity <= 7;
        if ("MOVIE".equals(category)) return quantity >= 1 && quantity <= 6;
        if ("SHOP".equals(category)) return quantity >= 1 && quantity <= 3;
        if ("GIFT".equals(category) || "INSURANCE".equals(category)) return quantity == 1;
        return false;
    }

    private long readWholeVnd(Object value, String fieldName) {
        if (!(value instanceof Number)) throw new IllegalStateException(fieldName + " không hợp lệ.");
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

    private static String formatVnd(long value) {
        return java.text.NumberFormat.getNumberInstance(new java.util.Locale("vi", "VN")).format(value) + " đ";
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private String readableError(Exception error) {
        String message = error == null ? null : error.getLocalizedMessage();
        return message == null || message.trim().isEmpty()
                ? "Không thể thanh toán tiện ích. Vui lòng thử lại." : message;
    }
}
