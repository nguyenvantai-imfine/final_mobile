package com.example.ck_mobile.ui.officer;

import android.app.AlertDialog;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.ck_mobile.R;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.WriteBatch;

import java.security.SecureRandom;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Officer queue with 3 Filter Tabs (PENDING, APPROVED, REJECTED) and real-time SnapshotListener. */
public class OfficerSavingRequestsActivity extends BaseSecureActivity {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String FILTER_PENDING = "PENDING";
    private static final String FILTER_APPROVED = "APPROVED";
    private static final String FILTER_REJECTED = "REJECTED";

    private LinearLayout rootList;
    private LinearLayout cardContainer;
    private MaterialButton btnFilterPending;
    private MaterialButton btnFilterApproved;
    private MaterialButton btnFilterRejected;

    private String selectedFilter = FILTER_PENDING;
    private ListenerRegistration liveRequestsListener;

    private final List<DocumentSnapshot> pendingRequests = new ArrayList<>();
    private final List<DocumentSnapshot> approvedRequests = new ArrayList<>();
    private final List<DocumentSnapshot> rejectedRequests = new ArrayList<>();

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_OFFICER;
    }

    @Override
    protected void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);

        rootList = new LinearLayout(this);
        rootList.setOrientation(LinearLayout.VERTICAL);
        rootList.setPadding(dp(18), dp(20), dp(18), dp(28));
        rootList.setBackgroundColor(0xFFF5F7FA);
        scroll.addView(rootList);
        setContentView(scroll);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, 0, 0, dp(8));

        android.widget.ImageView btnBack = new android.widget.ImageView(this);
        btnBack.setImageResource(R.drawable.ic_arrow_back);
        btnBack.setColorFilter(0xFF1A1C1D);
        btnBack.setPadding(dp(4), dp(4), dp(12), dp(4));
        btnBack.setClickable(true);
        btnBack.setFocusable(true);
        btnBack.setContentDescription("Quay lại");
        btnBack.setOnClickListener(v -> finish());
        header.addView(btnBack, new LinearLayout.LayoutParams(dp(36), dp(36)));

        TextView title = text("Yêu cầu mở sổ tiết kiệm", 21, true);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        rootList.addView(header);

        TextView note = text("Khi chấp thuận, hệ thống sẽ trích tiền Checking, tạo sổ Saving và ghi nhận giao dịch trong cùng một batch.", 13, false);
        note.setPadding(0, dp(4), 0, dp(12));
        rootList.addView(note);

        setupFilterTabs();

        cardContainer = new LinearLayout(this);
        cardContainer.setOrientation(LinearLayout.VERTICAL);
        rootList.addView(cardContainer, matchWrap());
    }

    private void setupFilterTabs() {
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);

        LinearLayout tabLayout = new LinearLayout(this);
        tabLayout.setOrientation(LinearLayout.HORIZONTAL);
        tabLayout.setPadding(0, 0, 0, dp(12));

        btnFilterPending = new MaterialButton(this);
        btnFilterPending.setText("Chờ duyệt (0)");
        btnFilterPending.setTextSize(13);

        btnFilterApproved = new MaterialButton(this);
        btnFilterApproved.setText("Đã phê duyệt (0)");
        btnFilterApproved.setTextSize(13);

        btnFilterRejected = new MaterialButton(this);
        btnFilterRejected.setText("Đã từ chối (0)");
        btnFilterRejected.setTextSize(13);

        LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnParams.setMarginEnd(dp(8));

        tabLayout.addView(btnFilterPending, btnParams);
        tabLayout.addView(btnFilterApproved, btnParams);
        tabLayout.addView(btnFilterRejected, btnParams);
        hsv.addView(tabLayout);
        rootList.addView(hsv);

        btnFilterPending.setOnClickListener(v -> selectFilter(FILTER_PENDING));
        btnFilterApproved.setOnClickListener(v -> selectFilter(FILTER_APPROVED));
        btnFilterRejected.setOnClickListener(v -> selectFilter(FILTER_REJECTED));

        updateFilterStyles();
    }

    private void selectFilter(String filter) {
        selectedFilter = filter;
        updateFilterStyles();
        renderActiveRequests();
    }

    private void updateFilterStyles() {
        setButtonStyle(btnFilterPending, FILTER_PENDING.equals(selectedFilter));
        setButtonStyle(btnFilterApproved, FILTER_APPROVED.equals(selectedFilter));
        setButtonStyle(btnFilterRejected, FILTER_REJECTED.equals(selectedFilter));
    }

    private void setButtonStyle(MaterialButton btn, boolean isSelected) {
        if (btn == null) return;
        if (isSelected) {
            btn.setBackgroundColor(0xFF7B0049);
            btn.setTextColor(0xFFFFFFFF);
            btn.setStrokeWidth(0);
        } else {
            btn.setBackgroundColor(0xFFFFFFFF);
            btn.setTextColor(0xFF1A1C1D);
            btn.setStrokeColor(android.content.res.ColorStateList.valueOf(0xFF8A7079));
            btn.setStrokeWidth(dp(1));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        startLiveSavingRequestsListener();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (liveRequestsListener != null) {
            liveRequestsListener.remove();
            liveRequestsListener = null;
        }
    }

    private void startLiveSavingRequestsListener() {
        if (liveRequestsListener != null) liveRequestsListener.remove();

        liveRequestsListener = db.collection("saving_requests")
                .addSnapshotListener((snapshot, error) -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (error != null) {
                        showError("Không thể tải danh sách yêu cầu: " + error.getMessage());
                        return;
                    }

                    pendingRequests.clear();
                    approvedRequests.clear();
                    rejectedRequests.clear();

                    if (snapshot != null && !snapshot.isEmpty()) {
                        List<DocumentSnapshot> docs = new ArrayList<>(snapshot.getDocuments());
                        docs.sort(Comparator.comparingLong((DocumentSnapshot d) -> timestampMillis(d.get("createdAt"))).reversed());

                        for (DocumentSnapshot doc : docs) {
                            String st = doc.getString("status");
                            if ("APPROVED".equalsIgnoreCase(st)) {
                                approvedRequests.add(doc);
                            } else if ("REJECTED".equalsIgnoreCase(st)) {
                                rejectedRequests.add(doc);
                            } else {
                                pendingRequests.add(doc);
                            }
                        }
                    }

                    updateFilterCounts();
                    renderActiveRequests();
                });
    }

    private void updateFilterCounts() {
        if (btnFilterPending != null) btnFilterPending.setText("Chờ duyệt (" + pendingRequests.size() + ")");
        if (btnFilterApproved != null) btnFilterApproved.setText("Đã phê duyệt (" + approvedRequests.size() + ")");
        if (btnFilterRejected != null) btnFilterRejected.setText("Đã từ chối (" + rejectedRequests.size() + ")");
    }

    private List<DocumentSnapshot> getActiveList() {
        if (FILTER_APPROVED.equals(selectedFilter)) return approvedRequests;
        if (FILTER_REJECTED.equals(selectedFilter)) return rejectedRequests;
        return pendingRequests;
    }

    private void renderActiveRequests() {
        if (cardContainer == null) return;
        cardContainer.removeAllViews();

        List<DocumentSnapshot> activeList = getActiveList();
        if (activeList.isEmpty()) {
            String label = FILTER_APPROVED.equals(selectedFilter) ? "đã phê duyệt"
                    : FILTER_REJECTED.equals(selectedFilter) ? "đã từ chối" : "đang chờ duyệt";
            TextView emptyMsg = text("Không có yêu cầu " + label + ".", 14, false);
            emptyMsg.setPadding(0, dp(16), 0, dp(16));
            cardContainer.addView(emptyMsg);
            return;
        }

        for (DocumentSnapshot request : activeList) {
            addRequestCard(request);
        }
    }

    private void addRequestCard(DocumentSnapshot request) {
        MaterialCardView card = new MaterialCardView(this);
        card.setRadius(dp(14));
        card.setCardElevation(dp(2));
        card.setCardBackgroundColor(0xFFFFFFFF);
        LinearLayout.LayoutParams cardParams = matchWrap();
        cardParams.topMargin = dp(12);
        cardContainer.addView(card, cardParams);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(15), dp(13), dp(15), dp(13));
        card.addView(content);

        String uid = request.getString("ownerUid");
        TextView customer = text("Đang tải hồ sơ khách hàng...", 15, true);
        content.addView(customer);
        if (uid != null) {
            db.collection("users").document(uid).get().addOnSuccessListener(user -> {
                if (isFinishing() || isDestroyed()) return;
                String name = user.getString("fullName");
                customer.setText("Khách hàng: " + (name == null || name.trim().isEmpty() ? uid : name));
            }).addOnFailureListener(error -> customer.setText("Khách hàng: " + (uid == null ? "Không rõ" : uid)));
        }

        Number amount = number(request, "amount");
        Number term = number(request, "termMonths");
        Number rate = number(request, "annualRateBps");
        String sourceNumber = request.getString("sourceAccountNumber");
        String status = request.getString("status");

        StringBuilder detailText = new StringBuilder();
        detailText.append("TK nguồn: ").append(sourceNumber == null ? "—" : sourceNumber);
        detailText.append("\nSố tiền: ").append(money(amount == null ? 0 : amount.longValue()));
        detailText.append("\nKỳ hạn: ").append(term == null ? "—" : term.intValue()).append(" tháng");
        detailText.append("\nLãi suất lúc gửi yêu cầu: ").append(rate == null ? "—" : String.format(Locale.US, "%.2f%%/năm", rate.doubleValue() / 100.0));

        if ("APPROVED".equalsIgnoreCase(status)) {
            String openedAcc = request.getString("openedAccountNumber");
            detailText.append("\n\nTRẠNG THÁI: ĐÃ PHÊ DUYỆT");
            if (openedAcc != null) detailText.append("\nSổ tiết kiệm đã mở: ").append(openedAcc);
        } else if ("REJECTED".equalsIgnoreCase(status)) {
            String reason = request.getString("rejectionReason");
            detailText.append("\n\nTRẠNG THÁI: ĐÃ TỪ CHỐI");
            if (reason != null) detailText.append("\nLý do: ").append(reason);
        }

        TextView detail = text(detailText.toString(), 13, false);
        detail.setPadding(0, dp(8), 0, dp(10));
        content.addView(detail);

        if ("PENDING".equalsIgnoreCase(status) || status == null) {
            LinearLayout actions = new LinearLayout(this);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            actions.setGravity(Gravity.END);
            content.addView(actions);

            MaterialButton reject = new MaterialButton(this);
            reject.setText("Từ chối");
            MaterialButton approve = new MaterialButton(this);
            approve.setText("Duyệt và mở sổ");

            LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(0, dp(48), 1f);
            actionParams.setMarginEnd(dp(8));
            actions.addView(reject, actionParams);
            actions.addView(approve, new LinearLayout.LayoutParams(0, dp(48), 1f));

            reject.setOnClickListener(v -> rejectRequest(request, reject, approve));
            approve.setOnClickListener(v -> confirmApproval(request, reject, approve));
        }
    }

    private void confirmApproval(DocumentSnapshot request, MaterialButton reject, MaterialButton approve) {
        new AlertDialog.Builder(this)
                .setTitle("Xác nhận mở sổ")
                .setMessage("Hệ thống sẽ trừ tiền từ tài khoản thanh toán và tạo sổ tiết kiệm ngay sau khi giao dịch được xác nhận. Bạn muốn tiếp tục?")
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Xác nhận", (dialog, which) -> approveRequest(request, reject, approve))
                .show();
    }

    private void rejectRequest(DocumentSnapshot request, MaterialButton reject, MaterialButton approve) {
        EditText reasonInput = new EditText(this);
        reasonInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        reasonInput.setMinLines(2);
        reasonInput.setHint("Lý do từ chối (ít nhất 5 ký tự)");
        int padding = dp(20);
        LinearLayout wrapper = new LinearLayout(this);
        wrapper.setPadding(padding, dp(8), padding, 0);
        wrapper.addView(reasonInput, matchWrap());

        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Từ chối yêu cầu")
                .setView(wrapper).setNegativeButton("Hủy", null).setPositiveButton("Từ chối", null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String reason = reasonInput.getText().toString().trim();
            if (reason.length() < 5 || reason.length() > 200) {
                reasonInput.setError("Lý do cần từ 5 đến 200 ký tự.");
                return;
            }
            reject.setEnabled(false);
            approve.setEnabled(false);

            DocumentReference auditRef = db.collection("audit_logs").document();
            WriteBatch batch = db.batch();
            batch.update(request.getReference(),
                    "status", "REJECTED",
                    "reviewedBy", auth.getUid(),
                    "reviewedAt", FieldValue.serverTimestamp(),
                    "updatedAt", FieldValue.serverTimestamp(),
                    "rejectionReason", reason);

            Map<String, Object> before = new HashMap<>();
            before.put("status", "PENDING");
            Map<String, Object> after = new HashMap<>();
            after.put("status", "REJECTED");
            after.put("rejectionReason", reason);

            Map<String, Object> audit = new HashMap<>();
            audit.put("logId", auditRef.getId());
            audit.put("actorUid", auth.getUid());
            audit.put("actorRole", "OFFICER");
            audit.put("action", "REJECT_SAVING_REQUEST");
            audit.put("targetType", "USER");
            audit.put("targetId", request.getString("ownerUid"));
            audit.put("detail", reason);
            audit.put("before", before);
            audit.put("after", after);
            audit.put("createdAt", FieldValue.serverTimestamp());
            audit.put("savingRequestId", request.getId());
            batch.set(auditRef, audit);

            batch.commit().addOnSuccessListener(unused -> {
                if (isFinishing() || isDestroyed()) return;
                dialog.dismiss();
                Toast.makeText(this, "Đã từ chối yêu cầu.", Toast.LENGTH_SHORT).show();
            }).addOnFailureListener(error -> {
                reject.setEnabled(true);
                approve.setEnabled(true);
                showError("Không thể từ chối yêu cầu: " + error.getMessage());
            });
        }));
        dialog.show();
    }

    private void approveRequest(DocumentSnapshot request, MaterialButton reject, MaterialButton approve) {
        reject.setEnabled(false);
        approve.setEnabled(false);
        approve.setText("Đang xử lý...");

        String ownerUid = request.getString("ownerUid");
        String sourceId = request.getString("sourceAccountId");
        String rateId = request.getString("rateId");
        Number amountValue = number(request, "amount");
        Number termValue = number(request, "termMonths");
        Number requestedRateValue = number(request, "annualRateBps");

        if (ownerUid == null || sourceId == null || rateId == null || amountValue == null || termValue == null || requestedRateValue == null) {
            resetButtons(reject, approve);
            showError("Yêu cầu thiếu dữ liệu bắt buộc. Không thể mở sổ.");
            return;
        }

        long amount = amountValue.longValue();
        int termMonths = termValue.intValue();

        db.collection("accounts").document(sourceId).get().addOnSuccessListener(source -> {
            if (!source.exists()) {
                resetButtons(reject, approve);
                showError("Không tìm thấy tài khoản thanh toán nguồn.");
                return;
            }

            db.collection("rates").document(rateId).get().addOnSuccessListener(rate -> {
                if (isFinishing() || isDestroyed()) return;

                // Fix: Check rate existence and term matching without strict missing isDemo flag failure.
                if (!rate.exists() || "INACTIVE".equalsIgnoreCase(rate.getString("status"))
                        || intValue(rate, "termMonths") != termMonths) {
                    resetButtons(reject, approve);
                    showError("Lãi suất của kỳ hạn này đã ngừng áp dụng hoặc thay đổi. Vui lòng yêu cầu khách hàng gửi lại.");
                    return;
                }

                Number bpsValue = number(rate, "annualRateBps");
                Number balanceValue = number(source, "balance");
                Number availableValue = number(source, "availableBalance");

                if (bpsValue == null || balanceValue == null || availableValue == null
                        || !ownerUid.equals(source.getString("ownerUid"))
                        || !"CHECKING".equals(source.getString("type"))
                        || !"ACTIVE".equals(source.getString("status"))) {
                    resetButtons(reject, approve);
                    showError("Tài khoản nguồn không hợp lệ hoặc không thuộc khách hàng.");
                    return;
                }

                long balanceBefore = balanceValue.longValue();
                long availableBefore = availableValue.longValue();

                if (amount < 100000L || balanceBefore < amount || availableBefore < amount) {
                    resetButtons(reject, approve);
                    showError("Số dư khả dụng không đủ. Yêu cầu vẫn được giữ ở trạng thái chờ để xử lý lại.");
                    return;
                }

                commitApproval(request, source, rate, amount, termMonths,
                        balanceBefore, availableBefore, bpsValue.intValue(), reject, approve);
            }).addOnFailureListener(error -> {
                resetButtons(reject, approve);
                showError("Không đọc được lãi suất: " + error.getMessage());
            });
        }).addOnFailureListener(error -> {
            resetButtons(reject, approve);
            showError("Không đọc được tài khoản nguồn: " + error.getMessage());
        });
    }

    private void commitApproval(DocumentSnapshot request, DocumentSnapshot source, DocumentSnapshot rate,
                                long amount, int termMonths, long balanceBefore, long availableBefore,
                                int annualRateBps, MaterialButton reject, MaterialButton approve) {
        String ownerUid = request.getString("ownerUid");
        String sourceId = source.getId();
        String sourceNumber = source.getString("number");
        String requestId = request.getId();
        String accountNumber = generateAccountNumber();
        String savingAccountId = "acc_" + accountNumber;
        DocumentReference savingRef = db.collection("accounts").document(savingAccountId);
        DocumentReference txRef = db.collection("transactions").document();
        DocumentReference auditRef = db.collection("audit_logs").document();

        Date now = new Date();
        Calendar maturity = Calendar.getInstance();
        maturity.setTime(now);
        maturity.add(Calendar.MONTH, termMonths);
        Timestamp startTimestamp = new Timestamp(now);
        Timestamp maturityTimestamp = new Timestamp(maturity.getTime());
        long balanceAfter = balanceBefore - amount;
        long availableAfter = availableBefore - amount;

        WriteBatch batch = db.batch();
        batch.update(source.getReference(),
                "balance", balanceAfter,
                "availableBalance", availableAfter,
                "lastTransactionId", txRef.getId(),
                "updatedAt", FieldValue.serverTimestamp());

        Map<String, Object> saving = new HashMap<>();
        saving.put("ownerUid", ownerUid);
        saving.put("number", accountNumber);
        saving.put("type", "SAVING");
        saving.put("status", "ACTIVE");
        saving.put("balance", amount);
        saving.put("annualRateBps", annualRateBps);
        saving.put("rateId", rate.getId());
        saving.put("termMonths", termMonths);
        saving.put("startDate", startTimestamp);
        saving.put("maturityDate", maturityTimestamp);
        saving.put("savingRequestId", requestId);
        saving.put("createdAt", FieldValue.serverTimestamp());
        saving.put("updatedAt", FieldValue.serverTimestamp());
        batch.set(savingRef, saving);

        Map<String, Object> transaction = new HashMap<>();
        transaction.put("txId", txRef.getId());
        transaction.put("ownerUid", ownerUid);
        transaction.put("actorUid", auth.getUid());
        transaction.put("actorRole", "OFFICER");
        transaction.put("initiatedBy", "OFFICER");
        transaction.put("accountId", sourceId);
        transaction.put("accountNumber", sourceNumber);
        transaction.put("type", "SAVING_DEPOSIT");
        transaction.put("credit", false);
        transaction.put("amount", amount);
        transaction.put("fee", 0L);
        transaction.put("status", "SUCCESS");
        transaction.put("description", "Trích tiền mở sổ tiết kiệm " + accountNumber);
        transaction.put("balanceBefore", balanceBefore);
        transaction.put("balanceAfter", balanceAfter);
        transaction.put("availableBalanceBefore", availableBefore);
        transaction.put("availableBalanceAfter", availableAfter);
        transaction.put("relatedAccountId", savingAccountId);
        transaction.put("savingRequestId", requestId);
        transaction.put("channel", "TDT_DEMO");
        transaction.put("isDemo", true);
        transaction.put("createdAt", FieldValue.serverTimestamp());
        batch.set(txRef, transaction);

        batch.update(request.getReference(),
                "status", "APPROVED",
                "reviewedBy", auth.getUid(),
                "reviewedAt", FieldValue.serverTimestamp(),
                "updatedAt", FieldValue.serverTimestamp(),
                "openedAccountId", savingAccountId,
                "openedAccountNumber", accountNumber,
                "transactionId", txRef.getId());

        Map<String, Object> beforeAudit = new HashMap<>();
        beforeAudit.put("checkingBalance", balanceBefore);
        beforeAudit.put("availableBalance", availableBefore);
        Map<String, Object> afterAudit = new HashMap<>();
        afterAudit.put("checkingBalance", balanceAfter);
        afterAudit.put("availableBalance", availableAfter);
        afterAudit.put("savingAccountId", savingAccountId);
        afterAudit.put("savingAccountNumber", accountNumber);
        afterAudit.put("amount", amount);

        Map<String, Object> audit = new HashMap<>();
        audit.put("logId", auditRef.getId());
        audit.put("actorUid", auth.getUid());
        audit.put("actorRole", "OFFICER");
        audit.put("action", "OPEN_SAVING_FROM_REQUEST");
        audit.put("targetType", "USER");
        audit.put("targetId", ownerUid);
        audit.put("detail", "Officer approved savings request and transferred funds from Checking to Saving.");
        audit.put("before", beforeAudit);
        audit.put("after", afterAudit);
        audit.put("createdAt", FieldValue.serverTimestamp());
        audit.put("savingRequestId", requestId);
        batch.set(auditRef, audit);

        batch.commit().addOnSuccessListener(unused -> {
            if (isFinishing() || isDestroyed()) return;
            Toast.makeText(this, "Đã mở sổ tiết kiệm " + accountNumber + " và trích tiền thành công.", Toast.LENGTH_LONG).show();
        }).addOnFailureListener(error -> {
            resetButtons(reject, approve);
            showError("Giao dịch chưa được thực hiện. Yêu cầu vẫn giữ nguyên nếu batch bị từ chối: " + error.getMessage());
        });
    }

    private void resetButtons(MaterialButton reject, MaterialButton approve) {
        reject.setEnabled(true);
        approve.setEnabled(true);
        approve.setText("Duyệt và mở sổ");
    }

    private String generateAccountNumber() {
        StringBuilder result = new StringBuilder(12);
        for (int i = 0; i < 12; i++) result.append(RANDOM.nextInt(10));
        return result.toString();
    }

    private Number number(DocumentSnapshot doc, String key) {
        Object value = doc.get(key);
        return value instanceof Number ? (Number) value : null;
    }

    private int intValue(DocumentSnapshot doc, String key) {
        Number value = number(doc, key);
        return value == null ? -1 : value.intValue();
    }

    private long timestampMillis(Object value) {
        return value instanceof Timestamp ? ((Timestamp) value).toDate().getTime() : 0L;
    }

    private String money(long value) {
        return NumberFormat.getNumberInstance(new Locale("vi", "VN")).format(value) + " VNĐ";
    }

    private TextView text(String value, int size, boolean bold) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(0xFF173452);
        if (bold) text.setTypeface(null, android.graphics.Typeface.BOLD);
        return text;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private void showError(String message) { Toast.makeText(this, message, Toast.LENGTH_LONG).show(); }
    private int dp(int value) { return (int) (value * getResources().getDisplayMetrics().density + 0.5f); }
}