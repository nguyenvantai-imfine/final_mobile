package com.example.ck_mobile.repository;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Read-only access to the root-level Firestore collections used by the TDT Bank app.
 * All customer lookups are scoped to the authenticated UID. Officer queries rely on
 * the officer-only Firestore Rules. Sensitive writes remain server-side.
 */
public class BankDataRepository {
    public interface ProfileCallback {
        void onSuccess(DocumentSnapshot user, DocumentSnapshot kyc);
        void onError(String message);
    }

    public interface CustomersCallback {
        void onSuccess(List<CustomerRecord> customers);
        void onError(String message);
    }

    public interface RatesCallback {
        void onSuccess(List<RateRecord> rates);
        void onError(String message);
    }

    public interface CatalogCallback<T> {
        void onSuccess(List<T> items);
        void onError(String message);
    }

    public interface CountCallback {
        void onSuccess(int count);
        void onError(String message);
    }

    public interface AuditCallback {
        void onSuccess(List<AuditRecord> records);
        void onError(String message);
    }

    public interface DashboardCallback {
        void onSuccess(OfficerDashboardData data);
        void onError(String message);
    }

    public static class CustomerRecord {
        public String uid;
        public String fullName;
        public String email;
        public String phone;
        public String address;
        public String status;
        public String kycStatus;
        public String accountNumber;
        public int accountCount;
        public long createdAtMillis;
    }

    public static class RateRecord {
        public String id;
        public int termMonths;
        public double annualRatePercent;
        public boolean active;
        public String effectiveFrom;
    }

    public static class ServiceRecord {
        public String id;
        public String category;
        public String providerCode;
        public String providerName;
        public String title;
        public int displayOrder;
    }

    public static class BranchRecord {
        public String id;
        public String name;
        public String address;
        public String phone;
        public String openHours;
        public double latitude;
        public double longitude;
    }

    public static class AuditRecord {
        public String id;
        public String action;
        public String targetType;
        public String targetId;
        public String detail;
        public String actorUid;
        public String createdAt;
    }

    public static class OfficerDashboardData {
        public int customerCount;
        public int activeCustomerCount;
        public int lockedCustomerCount;
        public int pendingKycCount;
        public int accountCount;
        public int newAccountsThisMonth;
        public long totalDepositBalance;
        public double highestTermRate;
        public int highestTermMonths;
        public List<CustomerRecord> pendingCustomers = new ArrayList<>();
    }

    private final FirebaseFirestore db;

    public BankDataRepository() {
        db = FirebaseFirestore.getInstance();
    }

    public void getProfile(String uid, ProfileCallback callback) {
        if (uid == null || uid.trim().isEmpty()) {
            callback.onError("Không xác định được tài khoản đăng nhập.");
            return;
        }
        db.collection("users").document(uid).get()
                .addOnSuccessListener(user -> {
                    if (user == null || !user.exists()) {
                        callback.onError("Không tìm thấy hồ sơ người dùng trên Firestore.");
                        return;
                    }
                    db.collection("kyc").document(uid).get()
                            .addOnSuccessListener(kyc -> callback.onSuccess(user, kyc))
                            .addOnFailureListener(error ->
                                    callback.onError("Không thể tải trạng thái eKYC: " + message(error)));
                })
                .addOnFailureListener(error ->
                        callback.onError("Không thể tải hồ sơ: " + message(error)));
    }

    /** Officer-only: returns actual CUSTOMER users joined with their root accounts and KYC docs. */
    public void getCustomers(CustomersCallback callback) {
        db.collection("users")
                .whereEqualTo("role", "CUSTOMER")
                .get()
                .addOnSuccessListener(users -> {
                    db.collection("accounts")
                            .get()
                            .addOnSuccessListener(accounts -> {
                                db.collection("kyc")
                                        .get()
                                        .addOnSuccessListener(kycs -> {
                                            Map<String, Integer> counts = new HashMap<>();
                                            Map<String, String> checkingNumbers = new HashMap<>();

                                            for (DocumentSnapshot account : accounts.getDocuments()) {
                                                String owner = account.getString("ownerUid");
                                                if (owner == null || owner.trim().isEmpty()) {
                                                    continue;
                                                }

                                                counts.put(owner, value(counts.get(owner)) + 1);
                                                if ("CHECKING".equalsIgnoreCase(account.getString("type"))) {
                                                    checkingNumbers.put(owner, account.getString("number"));
                                                }
                                            }

                                            Map<String, String> kycStatuses = new HashMap<>();
                                            for (DocumentSnapshot kyc : kycs.getDocuments()) {
                                                String status = kyc.getString("status");
                                                if (status != null) {
                                                    kycStatuses.put(kyc.getId(), status);
                                                }
                                            }

                                            List<CustomerRecord> result = new ArrayList<>();
                                            for (DocumentSnapshot user : users.getDocuments()) {
                                                CustomerRecord item = new CustomerRecord();
                                                item.uid = user.getId();
                                                item.fullName = text(user.getString("fullName"), "Chưa cập nhật tên");
                                                item.email = text(user.getString("email"), "");
                                                item.phone = text(user.getString("phone"), "Chưa cập nhật");
                                                item.address = text(user.getString("address"), "Chưa cập nhật");
                                                item.status = text(user.getString("status"), "UNKNOWN");
                                                item.kycStatus = text(
                                                        kycStatuses.get(item.uid),
                                                        text(user.getString("kycStatus"), "UNKNOWN")
                                                );
                                                item.accountCount = value(counts.get(item.uid));
                                                item.accountNumber = text(
                                                        checkingNumbers.get(item.uid),
                                                        "Chưa có tài khoản thanh toán"
                                                );
                                                item.createdAtMillis = millis(user.get("createdAt"));
                                                result.add(item);
                                            }

                                            Collections.sort(
                                                    result,
                                                    Comparator.comparing(item ->
                                                            item.fullName.toLowerCase(Locale.ROOT))
                                            );
                                            callback.onSuccess(result);
                                        })
                                        .addOnFailureListener(error ->
                                                callback.onError("Không thể tải dữ liệu eKYC: " + message(error)));
                            })
                            .addOnFailureListener(error ->
                                    callback.onError("Không thể tải danh sách tài khoản: " + message(error)));
                })
                .addOnFailureListener(error ->
                        callback.onError("Không thể tải danh sách khách hàng: " + message(error)));
    }

    public void getActiveRates(RatesCallback callback) {
        db.collection("rates").whereEqualTo("active", true).get()
                .addOnSuccessListener(snapshot -> {
                    List<RateRecord> result = new ArrayList<>();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        Number months = doc.get("termMonths") instanceof Number
                                ? (Number) doc.get("termMonths") : null;
                        Number bps = doc.get("annualRateBps") instanceof Number
                                ? (Number) doc.get("annualRateBps") : null;
                        if (months == null || bps == null) continue;
                        RateRecord rate = new RateRecord();
                        rate.id = doc.getId();
                        rate.termMonths = months.intValue();
                        rate.annualRatePercent = bps.doubleValue() / 100.0;
                        rate.active = Boolean.TRUE.equals(doc.getBoolean("active"));
                        rate.effectiveFrom = formatDate(doc.get("effectiveFrom"));
                        result.add(rate);
                    }
                    Collections.sort(result, Comparator.comparingInt(rate -> rate.termMonths));
                    callback.onSuccess(result);
                })
                .addOnFailureListener(error ->
                        callback.onError("Không thể tải biểu lãi suất: " + message(error)));
    }

    public void getPendingOrderCount(String uid, CountCallback callback) {
        if (uid == null || uid.trim().isEmpty()) {
            callback.onError("Không xác định được người dùng.");
            return;
        }
        db.collection("orders").whereEqualTo("ownerUid", uid).get()
                .addOnSuccessListener(snapshot -> {
                    int count = 0;
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        String status = doc.getString("status");
                        if ("PENDING".equalsIgnoreCase(status)
                                || "UNPAID".equalsIgnoreCase(status)
                                || "OVERDUE".equalsIgnoreCase(status)
                                || "CREATED".equalsIgnoreCase(status)) {
                            count++;
                        }
                    }
                    callback.onSuccess(count);
                })
                .addOnFailureListener(error ->
                        callback.onError("Không thể tải hóa đơn chờ thanh toán: " + message(error)));
    }

    public void getRecentAuditLogs(int limit, AuditCallback callback) {
        db.collection("audit_logs")
                .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
                .limit(Math.max(1, limit))
                .get()
                .addOnSuccessListener(snapshot -> {
                    List<AuditRecord> result = new ArrayList<>();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        AuditRecord item = new AuditRecord();
                        item.id = doc.getId();
                        item.action = text(doc.getString("action"), "UNKNOWN");
                        item.targetType = text(doc.getString("targetType"), "");
                        item.targetId = text(doc.getString("targetId"), "");
                        item.detail = text(doc.getString("detail"), "");
                        item.actorUid = text(doc.getString("actorUid"), "");
                        item.createdAt = formatDateTime(doc.get("createdAt"));
                        result.add(item);
                    }
                    callback.onSuccess(result);
                })
                .addOnFailureListener(error ->
                        callback.onError("Không thể tải nhật ký kiểm toán: " + message(error)));
    }

    public void getActiveServices(CatalogCallback<ServiceRecord> callback) {
        db.collection("service_catalog").whereEqualTo("active", true).get()
                .addOnSuccessListener(snapshot -> {
                    List<ServiceRecord> result = new ArrayList<>();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        ServiceRecord item = new ServiceRecord();
                        item.id = doc.getId();
                        item.category = text(doc.getString("category"), "");
                        item.providerCode = text(doc.getString("providerCode"), "");
                        item.providerName = text(doc.getString("providerName"), "");
                        item.title = text(doc.getString("title"), item.providerName);
                        item.displayOrder = doc.getLong("displayOrder") == null
                                ? 0 : doc.getLong("displayOrder").intValue();
                        result.add(item);
                    }
                    Collections.sort(result, Comparator.comparingInt(item -> item.displayOrder));
                    callback.onSuccess(result);
                })
                .addOnFailureListener(error ->
                        callback.onError("Không thể tải danh mục tiện ích: " + message(error)));
    }

    public void getActiveBranches(CatalogCallback<BranchRecord> callback) {
        db.collection("branches").whereEqualTo("active", true).get()
                .addOnSuccessListener(snapshot -> {
                    List<BranchRecord> result = new ArrayList<>();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        BranchRecord item = new BranchRecord();
                        item.id = doc.getId();
                        item.name = text(doc.getString("name"), "Chi nhánh TDT Bank");
                        item.address = text(doc.getString("address"), "Chưa cập nhật địa chỉ");
                        item.phone = text(doc.getString("phone"), "Chưa cập nhật");
                        item.openHours = text(doc.getString("openHours"), "Chưa cập nhật");
                        Number lat = doc.get("lat") instanceof Number ? (Number) doc.get("lat") : null;
                        Number lng = doc.get("lng") instanceof Number ? (Number) doc.get("lng") : null;
                        item.latitude = lat == null ? 0 : lat.doubleValue();
                        item.longitude = lng == null ? 0 : lng.doubleValue();
                        result.add(item);
                    }
                    Collections.sort(result, Comparator.comparing(item -> item.name.toLowerCase(Locale.ROOT)));
                    callback.onSuccess(result);
                })
                .addOnFailureListener(error ->
                        callback.onError("Không thể tải danh sách chi nhánh: " + message(error)));
    }

    /** Aggregates dashboard KPIs from users, accounts, KYC and rates; never uses UI sample constants. */
    public void getOfficerDashboard(DashboardCallback callback) {
        getCustomers(new CustomersCallback() {
            @Override
            public void onSuccess(List<CustomerRecord> customers) {
                db.collection("accounts").get().addOnSuccessListener(accounts ->
                        getActiveRates(new RatesCallback() {
                            @Override
                            public void onSuccess(List<RateRecord> rates) {
                                OfficerDashboardData data = new OfficerDashboardData();
                                data.customerCount = customers.size();
                                Date monthStart = monthStart();
                                for (CustomerRecord customer : customers) {
                                    if ("ACTIVE".equalsIgnoreCase(customer.status)) data.activeCustomerCount++;
                                    if ("LOCKED".equalsIgnoreCase(customer.status)) data.lockedCustomerCount++;
                                    if ("PENDING".equalsIgnoreCase(customer.kycStatus)) {
                                        data.pendingKycCount++;
                                        if (data.pendingCustomers.size() < 3) data.pendingCustomers.add(customer);
                                    }
                                }
                                data.accountCount = accounts.size();
                                for (DocumentSnapshot account : accounts.getDocuments()) {
                                    if ("CHECKING".equalsIgnoreCase(account.getString("type"))
                                            || "SAVING".equalsIgnoreCase(account.getString("type"))) {
                                        Object balance = account.get("availableBalance");
                                        if (!(balance instanceof Number)) balance = account.get("balance");
                                        if (balance instanceof Number) {
                                            data.totalDepositBalance += ((Number) balance).longValue();
                                        }
                                    }
                                    if (millis(account.get("createdAt")) >= monthStart.getTime()) {
                                        data.newAccountsThisMonth++;
                                    }
                                }
                                for (RateRecord rate : rates) {
                                    if (rate.termMonths >= data.highestTermMonths) {
                                        data.highestTermMonths = rate.termMonths;
                                        data.highestTermRate = rate.annualRatePercent;
                                    }
                                }
                                callback.onSuccess(data);
                            }

                            @Override
                            public void onError(String message) {
                                callback.onError(message);
                            }
                        })
                ).addOnFailureListener(error ->
                        callback.onError("Không thể thống kê tài khoản: " + message(error)));
            }

            @Override
            public void onError(String message) {
                callback.onError(message);
            }
        });
    }

    private static int value(Integer value) { return value == null ? 0 : value; }
    private static String text(String value, String fallback) {
        return value == null || value.trim().isEmpty() ? fallback : value.trim();
    }
    private static long millis(Object value) {
        if (value instanceof Timestamp) return ((Timestamp) value).toDate().getTime();
        if (value instanceof Date) return ((Date) value).getTime();
        return 0L;
    }
    private static String formatDate(Object value) {
        long millis = millis(value);
        return millis == 0L ? "Chưa cập nhật"
                : new SimpleDateFormat("dd/MM/yyyy", new Locale("vi", "VN")).format(new Date(millis));
    }
    private static String formatDateTime(Object value) {
        long millis = millis(value);
        return millis == 0L ? "Chưa cập nhật"
                : new SimpleDateFormat("dd/MM/yyyy HH:mm", new Locale("vi", "VN")).format(new Date(millis));
    }
    private static Date monthStart() {
        java.util.Calendar calendar = java.util.Calendar.getInstance();
        calendar.set(java.util.Calendar.DAY_OF_MONTH, 1);
        calendar.set(java.util.Calendar.HOUR_OF_DAY, 0);
        calendar.set(java.util.Calendar.MINUTE, 0);
        calendar.set(java.util.Calendar.SECOND, 0);
        calendar.set(java.util.Calendar.MILLISECOND, 0);
        return calendar.getTime();
    }
    private static String message(Exception error) {
        return error != null && error.getLocalizedMessage() != null
                ? error.getLocalizedMessage() : "Vui lòng thử lại.";
    }
}