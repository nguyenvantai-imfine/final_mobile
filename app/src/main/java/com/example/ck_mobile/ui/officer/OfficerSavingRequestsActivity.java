package com.example.ck_mobile.ui.officer;

import android.app.AlertDialog;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.WriteBatch;

import java.security.SecureRandom;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Officer queue. Approval debits Checking, creates Saving + ledger + audit, and closes request atomically. */
public class OfficerSavingRequestsActivity extends BaseSecureActivity {
    private static final SecureRandom RANDOM = new SecureRandom();
    private LinearLayout list;
    private MaterialButton refreshButton;
    private boolean loading;

    @Override protected String getRequiredRole() { return AuthSessionHelper.ROLE_OFFICER; }

    @Override protected void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(18), dp(20), dp(18), dp(28));
        list.setBackgroundColor(0xFFF5F7FA);
        scroll.addView(list);
        setContentView(scroll);

        TextView title = text("Yêu cầu mở sổ tiết kiệm", 23, true);
        list.addView(title);
        TextView note = text("Khi chấp thuận, hệ thống sẽ trích tiền Checking, tạo sổ Saving và ghi nhận giao dịch trong cùng một batch.", 13, false);
        note.setPadding(0, dp(6), 0, dp(12));
        list.addView(note);
        refreshButton = new MaterialButton(this);
        refreshButton.setText("Làm mới danh sách");
        list.addView(refreshButton, matchWrap());
        refreshButton.setOnClickListener(v -> load());
        list.addView(text("Đang tải yêu cầu...", 14, false));
    }

    @Override protected void onResume() { super.onResume(); load(); }

    private void load() {
        if (loading || list == null) return;
        loading = true;
        if (refreshButton != null) refreshButton.setEnabled(false);
        db.collection("saving_requests").whereEqualTo("status", "PENDING").get()
                .addOnSuccessListener(snapshot -> {
                    if (isFinishing() || isDestroyed()) return;
                    loading = false;
                    if (refreshButton != null) refreshButton.setEnabled(true);
                    if (list.getChildCount() > 3) list.removeViews(3, list.getChildCount() - 3);
                    List<DocumentSnapshot> requests = new ArrayList<>(snapshot.getDocuments());
                    requests.sort(Comparator.comparingLong((DocumentSnapshot d) -> timestampMillis(d.get("createdAt"))).reversed());
                    if (requests.isEmpty()) {
                        list.addView(text("Không có yêu cầu đang chờ duyệt.", 14, false));
                        return;
                    }
                    for (DocumentSnapshot request : requests) addRequestCard(request);
                })
                .addOnFailureListener(error -> {
                    loading = false;
                    if (refreshButton != null) refreshButton.setEnabled(true);
                    showError("Không tải được danh sách yêu cầu: " + error.getMessage());
                });
    }

    private void addRequestCard(DocumentSnapshot request) {
        MaterialCardView card = new MaterialCardView(this);
        card.setRadius(dp(14));
        card.setCardElevation(dp(2));
        card.setCardBackgroundColor(0xFFFFFFFF);
        LinearLayout.LayoutParams cardParams = matchWrap();
        cardParams.topMargin = dp(12);
        list.addView(card, cardParams);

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
        TextView detail = text("TK nguồn: " + (sourceNumber == null ? "—" : sourceNumber)
                + "\nSố tiền: " + money(amount == null ? 0 : amount.longValue())
                + "\nKỳ hạn: " + (term == null ? "—" : term.intValue()) + " tháng"
                + "\nLãi suất lúc gửi yêu cầu: " + (rate == null ? "—" : String.format(Locale.US, "%.2f%%/năm", rate.doubleValue() / 100.0)), 13, false);
        detail.setPadding(0, dp(8), 0, dp(10));
        content.addView(detail);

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
                Toast.makeText(this, "Đã từ chối yêu cầu và ghi audit.", Toast.LENGTH_SHORT).show();
                load();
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
                if (!rate.exists() || !Boolean.TRUE.equals(rate.getBoolean("active"))
                        || !Boolean.TRUE.equals(rate.getBoolean("isDemo"))
                        || !"SAVING".equals(rate.getString("productType"))
                        || intValue(rate, "termMonths") != termMonths
                        || intValue(rate, "annualRateBps") != requestedRateValue.intValue()) {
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
            load();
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
