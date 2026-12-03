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
                    db.collection("biometric_faces").document(uid).get()
                            .addOnSuccessListener(kyc -> callback.onSuccess(user, kyc))
                            .addOnFailureListener(error ->
                                    callback.onError("Không thể tải trạng thái eKYC: " + message(error)));
                })
                .addOnFailureListener(error ->
                        callback.onError("Không thể tải hồ sơ: " + message(error)));
    }

    /** Officer-only: returns actual CUSTOMER users joined with root accounts and biometric face review status. */
    public void getCustomers(CustomersCallback callback) {
        db.collection("users")
                .whereEqualTo("role", "CUSTOMER")
                .get()
                .addOnSuccessListener(users -> {
                    db.collection("accounts")
                            .get()
                            .addOnSuccessListener(accounts -> {
                                db.collection("biometric_faces")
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
                                                String status = kyc.getString("kycStatus");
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
                    if (snapshot != null && !snapshot.isEmpty()) {
                        for (DocumentSnapshot doc : snapshot.getDocuments()) {
                            BranchRecord item = new BranchRecord();
                            item.id = doc.getId();
                            item.name = text(doc.getString("name"), "Chi nhánh TDT Bank");
                            item.address = text(doc.getString("address"), "Chưa cập nhật địa chỉ");
                            item.phone = text(doc.getString("phone"), "19006868");
                            item.openHours = text(doc.getString("openHours"), "08:00 - 17:00");

                            Number lat = doc.get("latitude") instanceof Number ? (Number) doc.get("latitude") : (doc.get("lat") instanceof Number ? (Number) doc.get("lat") : null);
                            Number lng = doc.get("longitude") instanceof Number ? (Number) doc.get("longitude") : (doc.get("lng") instanceof Number ? (Number) doc.get("lng") : null);

                            if (lat != null && lng != null && lat.doubleValue() != 0 && lng.doubleValue() != 0) {
                                item.latitude = lat.doubleValue();
                                item.longitude = lng.doubleValue();
                            } else {
                                assignRealWorldCoordinates(item);
                            }
                            result.add(item);
                        }
                    }

                    boolean hasAtm = false;
                    for (BranchRecord item : result) {
                        if (item.name != null && item.name.toLowerCase(Locale.ROOT).contains("atm")) {
                            hasAtm = true;
                            break;
                        }
                    }

                    if (!hasAtm) {
                        BranchRecord a1 = new BranchRecord();
                        a1.id = "atm_vivocity_q7"; a1.name = "Cây ATM 24/7 • SC VivoCity Q.7";
                        a1.address = "1058 Nguyễn Văn Linh, Tân Phong, Quận 7, TP. HCM";
                        a1.phone = "19006868"; a1.openHours = "Mở cửa 24/7";
                        a1.latitude = 10.73030; a1.longitude = 106.69910;
                        result.add(a1);

                        BranchRecord a2 = new BranchRecord();
                        a2.id = "atm_lottemart_q7"; a2.name = "Cây ATM 24/7 • Lotte Mart Q.7";
                        a2.address = "469 Nguyễn Hữu Thọ, Tân Hưng, Quận 7, TP. HCM";
                        a2.phone = "19006868"; a2.openHours = "Mở cửa 24/7";
                        a2.latitude = 10.73600; a2.longitude = 106.69800;
                        result.add(a2);

                        BranchRecord a3 = new BranchRecord();
                        a3.id = "atm_crescent_q7"; a3.name = "Cây ATM 24/7 • Crescent Mall Q.7";
                        a3.address = "101 Tôn Dật Tiên, Tân Phú, Quận 7, TP. HCM";
                        a3.phone = "19006868"; a3.openHours = "Mở cửa 24/7";
                        a3.latitude = 10.72890; a3.longitude = 106.71920;
                        result.add(a3);
                    }

                    if (result.isEmpty()) {
                        result.addAll(getFallbackBranches());
                    }
                    Collections.sort(result, Comparator.comparing(item -> item.name.toLowerCase(Locale.ROOT)));
                    callback.onSuccess(result);
                })
                .addOnFailureListener(error -> callback.onSuccess(getFallbackBranches()));
    }

    private void assignRealWorldCoordinates(BranchRecord item) {
        String addr = item.address == null ? "" : item.address.toLowerCase(Locale.ROOT);
        String name = item.name == null ? "" : item.name.toLowerCase(Locale.ROOT);

        if (addr.contains("nguyễn hữu thọ") || name.contains("tân phong")) {
            if (name.contains("lotte")) {
                item.latitude = 10.73600; item.longitude = 106.69800;
            } else {
                item.latitude = 10.73266; item.longitude = 106.69977;
            }
        } else if (addr.contains("nguyễn văn linh") || name.contains("vivocity")) {
            item.latitude = 10.73030; item.longitude = 106.69910;
        } else if (addr.contains("tôn dật tiên") || name.contains("crescent")) {
            item.latitude = 10.72890; item.longitude = 106.71920;
        } else if (addr.contains("cộng hòa") || name.contains("tân bình")) {
            item.latitude = 10.80160; item.longitude = 106.65480;
        } else if (addr.contains("nguyễn huệ") || name.contains("quận 1")) {
            item.latitude = 10.77450; item.longitude = 106.70320;
        } else if (addr.contains("nam kỳ khởi nghĩa") || name.contains("quận 3")) {
            item.latitude = 10.78710; item.longitude = 106.68530;
        } else {
            item.latitude = 10.73266; item.longitude = 106.69977;
        }
    }

    private List<BranchRecord> getFallbackBranches() {
        List<BranchRecord> list = new ArrayList<>();

        BranchRecord b1 = new BranchRecord();
        b1.id = "branch_q7_tanphong"; b1.name = "TDTU - CN Tân Phong, Q.7";
        b1.address = "19 Nguyễn Hữu Thọ, Tân Phong, Quận 7, TP. HCM";
        b1.phone = "02837755035"; b1.openHours = "08:00 - 17:00";
        b1.latitude = 10.73266; b1.longitude = 106.69977;
        list.add(b1);

        BranchRecord b2 = new BranchRecord();
        b2.id = "atm_vivocity_q7"; b2.name = "Cây ATM 24/7 • SC VivoCity Q.7";
        b2.address = "1058 Nguyễn Văn Linh, Tân Phong, Quận 7, TP. HCM";
        b2.phone = "19006868"; b2.openHours = "Mở cửa 24/7";
        b2.latitude = 10.73030; b2.longitude = 106.69910;
        list.add(b2);

        BranchRecord b3 = new BranchRecord();
        b3.id = "atm_lottemart_q7"; b3.name = "Cây ATM 24/7 • Lotte Mart Q.7";
        b3.address = "469 Nguyễn Hữu Thọ, Tân Hưng, Quận 7, TP. HCM";
        b3.phone = "19006868"; b3.openHours = "Mở cửa 24/7";
        b3.latitude = 10.73600; b3.longitude = 106.69800;
        list.add(b3);

        BranchRecord b4 = new BranchRecord();
        b4.id = "branch_tb_conghoa"; b4.name = "Phòng Tín dụng • TDT Tân Bình";
        b4.address = "45 Cộng Hòa, Phường 4, Quận Tân Bình, TP. HCM";
        b4.phone = "02838112233"; b4.openHours = "08:00 - 17:00";
        b4.latitude = 10.80160; b4.longitude = 106.65480;
        list.add(b4);

        BranchRecord b5 = new BranchRecord();
        b5.id = "branch_q1_nguyenhue"; b5.name = "TDT Bank - Chi nhánh Quận 1";
        b5.address = "120 Nguyễn Huệ, Bến Nghé, Quận 1, TP. HCM";
        b5.phone = "02838229988"; b5.openHours = "08:00 - 17:00";
        b5.latitude = 10.77450; b5.longitude = 106.70320;
        list.add(b5);

        BranchRecord b6 = new BranchRecord();
        b6.id = "atm_crescent_q7"; b6.name = "Cây ATM 24/7 • Crescent Mall Q.7";
        b6.address = "101 Tôn Dật Tiên, Tân Phú, Quận 7, TP. HCM";
        b6.phone = "19006868"; b6.openHours = "Mở cửa 24/7";
        b6.latitude = 10.72890; b6.longitude = 106.71920;
        list.add(b6);

        return list;
    }

    /** Aggregates dashboard KPIs from users, accounts, biometric face reviews and rates. */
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
                                    if ("PENDING_REVIEW".equalsIgnoreCase(customer.kycStatus)
                                            || "PENDING".equalsIgnoreCase(customer.kycStatus)) {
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