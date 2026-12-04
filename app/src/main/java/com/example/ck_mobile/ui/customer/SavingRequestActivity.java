package com.example.ck_mobile.ui.customer;

import android.os.Bundle;
import android.text.InputType;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Customer request screen. It never debits money; only an Officer's atomic approval does. */
public class SavingRequestActivity extends BaseSecureActivity {
    private final List<AccountOption> accounts = new ArrayList<>();
    private final List<RateOption> rates = new ArrayList<>();
    private Spinner accountSpinner;
    private Spinner rateSpinner;
    private EditText amountInput;
    private MaterialButton submitButton;
    private LinearLayout historyContainer;
    private boolean accountsLoaded;
    private boolean ratesLoaded;

    @Override protected String getRequiredRole() { return AuthSessionHelper.ROLE_CUSTOMER; }

    @Override protected void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        buildScreen();
        loadAccounts();
        loadRates();
    }

    @Override protected void onResume() {
        super.onResume();
        if (historyContainer != null) loadRequestHistory();
    }

    private void buildScreen() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(20), dp(20), dp(24));
        root.setBackgroundColor(0xFFF5F7FA);
        scroll.addView(root);
        setContentView(scroll);

        TextView title = label("Mở tài khoản tiết kiệm", 23, true);
        root.addView(title);
        TextView note = label("Gửi yêu cầu để Officer kiểm tra. Tiền chỉ được trích từ tài khoản thanh toán khi yêu cầu được duyệt thành công.", 14, false);
        note.setPadding(0, dp(6), 0, dp(16));
        root.addView(note);

        root.addView(label("Tài khoản thanh toán nguồn", 14, true));
        accountSpinner = new Spinner(this);
        root.addView(accountSpinner, matchWrap());

        root.addView(label("Số tiền gửi (VNĐ)", 14, true));
        amountInput = new EditText(this);
        amountInput.setSingleLine(true);
        amountInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        amountInput.setHint("Tối thiểu 100.000 VNĐ");
        root.addView(amountInput, matchWrap());

        root.addView(label("Kỳ hạn và lãi suất", 14, true));
        rateSpinner = new Spinner(this);
        root.addView(rateSpinner, matchWrap());

        submitButton = new MaterialButton(this);
        submitButton.setText("Gửi yêu cầu mở sổ");
        submitButton.setEnabled(false);
        LinearLayout.LayoutParams submitParams = matchWrap();
        submitParams.topMargin = dp(18);
        root.addView(submitButton, submitParams);
        submitButton.setOnClickListener(v -> submitRequest());

        TextView historyTitle = label("Yêu cầu gần đây", 18, true);
        LinearLayout.LayoutParams historyParams = matchWrap();
        historyParams.topMargin = dp(26);
        root.addView(historyTitle, historyParams);
        historyContainer = new LinearLayout(this);
        historyContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(historyContainer, matchWrap());
    }

    private void loadAccounts() {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) return;
        db.collection("accounts").whereEqualTo("ownerUid", user.getUid())
                .whereEqualTo("type", "CHECKING").get()
                .addOnSuccessListener(snapshot -> {
                    if (isFinishing() || isDestroyed()) return;
                    accounts.clear();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        if (!"ACTIVE".equals(doc.getString("status"))) continue;
                        Number available = number(doc, "availableBalance");
                        Number balance = number(doc, "balance");
                        long spendable = available != null ? available.longValue()
                                : (balance == null ? 0L : balance.longValue());
                        String number = doc.getString("number");
                        accounts.add(new AccountOption(doc.getId(), number == null ? doc.getId() : number, spendable));
                    }
                    accounts.sort(Comparator.comparing(a -> a.number));
                    List<String> labels = new ArrayList<>();
                    for (AccountOption a : accounts) labels.add(a.number + " • Khả dụng " + money(a.available));
                    accountSpinner.setAdapter(new ArrayAdapter<>(this,
                            android.R.layout.simple_spinner_dropdown_item, labels));
                    accountsLoaded = true;
                    updateSubmitState();
                })
                .addOnFailureListener(error -> showError("Không tải được tài khoản thanh toán: " + error.getMessage()));
    }

    private void loadRates() {
        db.collection("rates").whereEqualTo("productType", "SAVING")
                .whereEqualTo("active", true).get()
                .addOnSuccessListener(snapshot -> {
                    if (isFinishing() || isDestroyed()) return;
                    rates.clear();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        Number months = number(doc, "termMonths");
                        Number bps = number(doc, "annualRateBps");
                        if (months == null || bps == null || !Boolean.TRUE.equals(doc.getBoolean("isDemo"))) continue;
                        int term = months.intValue();
                        if (term != 1 && term != 3 && term != 6 && term != 12) continue;
                        rates.add(new RateOption(doc.getId(), term, bps.intValue()));
                    }
                    rates.sort(Comparator.comparingInt(r -> r.termMonths));
                    List<String> labels = new ArrayList<>();
                    for (RateOption r : rates) labels.add(r.termMonths + " tháng • "
                            + String.format(Locale.forLanguageTag("vi-VN"), "%.2f%%/năm", r.annualRateBps / 100.0));
                    rateSpinner.setAdapter(new ArrayAdapter<>(this,
                            android.R.layout.simple_spinner_dropdown_item, labels));
                    ratesLoaded = true;
                    updateSubmitState();
                })
                .addOnFailureListener(error -> showError("Không tải được biểu lãi suất: " + error.getMessage()));
    }

    private void updateSubmitState() {
        if (submitButton == null) return;
        boolean ready = accountsLoaded && ratesLoaded && !accounts.isEmpty() && !rates.isEmpty();
        submitButton.setEnabled(ready);
        if (accountsLoaded && accounts.isEmpty()) {
            showError("Bạn chưa có tài khoản thanh toán đang hoạt động.");
        } else if (ratesLoaded && rates.isEmpty()) {
            showError("Ngân hàng chưa cấu hình lãi suất tiết kiệm đang áp dụng.");
        }
    }

    private void submitRequest() {
        if (accounts.isEmpty() || rates.isEmpty()) return;
        int accountPosition = accountSpinner.getSelectedItemPosition();
        int ratePosition = rateSpinner.getSelectedItemPosition();
        if (accountPosition < 0 || accountPosition >= accounts.size()
                || ratePosition < 0 || ratePosition >= rates.size()) return;
        long amount;
        try {
            amount = Long.parseLong(amountInput.getText().toString().trim().replaceAll("[,.\\s]", ""));
        } catch (Exception ignored) {
            amount = 0L;
        }
        if (amount < 100000L) {
            amountInput.setError("Số tiền tối thiểu là 100.000 VNĐ.");
            return;
        }
        AccountOption source = accounts.get(accountPosition);
        if (amount > source.available) {
            amountInput.setError("Số tiền vượt quá số dư khả dụng " + money(source.available));
            return;
        }
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) return;
        RateOption rate = rates.get(ratePosition);
        submitButton.setEnabled(false);
        Map<String, Object> data = new HashMap<>();
        data.put("ownerUid", user.getUid());
        data.put("sourceAccountId", source.id);
        data.put("sourceAccountNumber", source.number);
        data.put("amount", amount);
        data.put("termMonths", rate.termMonths);
        data.put("rateId", rate.id);
        data.put("annualRateBps", rate.annualRateBps);
        data.put("status", "PENDING");
        data.put("createdAt", FieldValue.serverTimestamp());
        data.put("updatedAt", FieldValue.serverTimestamp());
        db.collection("saving_requests").whereEqualTo("ownerUid", user.getUid()).get()
                .addOnSuccessListener(existing -> {
                    if (isFinishing() || isDestroyed()) return;
                    for (DocumentSnapshot pending : existing.getDocuments()) {
                        if ("PENDING".equals(pending.getString("status"))
                                && source.id.equals(pending.getString("sourceAccountId"))
                                && intValue(pending, "termMonths") == rate.termMonths) {
                            submitButton.setEnabled(true);
                            showError("Bạn đã có yêu cầu đang chờ duyệt cho tài khoản và kỳ hạn này.");
                            return;
                        }
                    }
                    db.collection("saving_requests").add(data)
                            .addOnSuccessListener(ref -> {
                                if (isFinishing() || isDestroyed()) return;
                                amountInput.setText("");
                                Toast.makeText(this, "Đã gửi yêu cầu. Tiền chưa bị trừ.", Toast.LENGTH_LONG).show();
                                loadRequestHistory();
                                submitButton.setEnabled(true);
                            })
                            .addOnFailureListener(error -> {
                                if (isFinishing() || isDestroyed()) return;
                                submitButton.setEnabled(true);
                                showError("Không thể gửi yêu cầu: " + error.getMessage());
                            });
                })
                .addOnFailureListener(error -> {
                    submitButton.setEnabled(true);
                    showError("Không thể kiểm tra yêu cầu đang chờ: " + error.getMessage());
                });
    }

    private void loadRequestHistory() {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null || historyContainer == null) return;
        db.collection("saving_requests").whereEqualTo("ownerUid", user.getUid()).get()
                .addOnSuccessListener(snapshot -> {
                    if (isFinishing() || isDestroyed()) return;
                    historyContainer.removeAllViews();
                    List<DocumentSnapshot> docs = new ArrayList<>(snapshot.getDocuments());
                    docs.sort((a, b) -> Long.compare(timestampMillis(b.get("createdAt")), timestampMillis(a.get("createdAt"))));
                    if (docs.isEmpty()) {
                        historyContainer.addView(label("Bạn chưa gửi yêu cầu nào.", 13, false));
                        return;
                    }
                    int count = Math.min(8, docs.size());
                    for (int i = 0; i < count; i++) {
                        DocumentSnapshot d = docs.get(i);
                        Number amount = number(d, "amount");
                        Number term = number(d, "termMonths");
                        String status = d.getString("status");
                        String statusLabel = "PENDING".equals(status) ? "Đang chờ Officer duyệt"
                                : "APPROVED".equals(status) ? "Đã mở sổ thành công • TK: " + safe(d.getString("openedAccountNumber"))
                                : "REJECTED".equals(status) ? "Đã bị từ chối: " + safe(d.getString("rejectionReason")) : "Không xác định";
                        TextView item = label(money(amount == null ? 0 : amount.longValue())
                                + " • " + (term == null ? "—" : term.intValue()) + " tháng\n" + statusLabel, 13, false);
                        item.setPadding(dp(12), dp(12), dp(12), dp(12));
                        item.setBackgroundColor(0xFFFFFFFF);
                        LinearLayout.LayoutParams params = matchWrap();
                        params.topMargin = dp(7);
                        historyContainer.addView(item, params);
                    }
                })
                .addOnFailureListener(error -> showError("Không tải được trạng thái yêu cầu: " + error.getMessage()));
    }

    private void showError(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private TextView label(String value, int size, boolean bold) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(0xFF173452);
        if (bold) text.setTypeface(null, android.graphics.Typeface.BOLD);
        text.setPadding(0, dp(9), 0, dp(5));
        return text;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private Number number(DocumentSnapshot doc, String key) {
        Object value = doc.get(key);
        return value instanceof Number ? (Number) value : null;
    }

    private int intValue(DocumentSnapshot doc, String key) {
        Number value = number(doc, key);
        return value == null ? -1 : value.intValue();
    }

    private String safe(String value) { return value == null || value.trim().isEmpty() ? "—" : value; }

    private long timestampMillis(Object value) {
        return value instanceof com.google.firebase.Timestamp ? ((com.google.firebase.Timestamp) value).toDate().getTime() : 0L;
    }

    private String money(long value) {
        return NumberFormat.getNumberInstance(new Locale("vi", "VN")).format(value) + " đ";
    }

    private int dp(int value) { return (int) (value * getResources().getDisplayMetrics().density + 0.5f); }

    private static class AccountOption {
        final String id, number;
        final long available;
        AccountOption(String id, String number, long available) { this.id = id; this.number = number; this.available = available; }
    }

    private static class RateOption {
        final String id;
        final int termMonths, annualRateBps;
        RateOption(String id, int termMonths, int annualRateBps) {
            this.id = id; this.termMonths = termMonths; this.annualRateBps = annualRateBps;
        }
    }
}
[1mdiff --git a/app/src/main/AndroidManifest.xml b/app/src/main/AndroidManifest.xml[m
[1mindex 0568850..7495804 100644[m
[1m--- a/app/src/main/AndroidManifest.xml[m
[1m+++ b/app/src/main/AndroidManifest.xml[m
[36m@@ -50,6 +50,7 @@[m
         <activity android:name=".ui.customer.CheckingDetailActivity" android:exported="false" />[m
         <activity android:name=".ui.customer.TransactionHistoryActivity" android:exported="false" android:windowSoftInputMode="adjustResize" />[m
         <activity android:name=".ui.customer.SavingDetailActivity" android:exported="false" />[m
[32m+[m[32m        <activity android:name=".ui.customer.SavingRequestActivity" android:exported="false" android:windowSoftInputMode="adjustResize" />[m
         <activity android:name=".ui.customer.MortgageDetailActivity" android:exported="false" />[m
         <activity android:name=".ui.customer.MortgageScheduleActivity" android:exported="false" />[m
         <activity android:name=".ui.customer.CustomerEkycFaceActivity" android:exported="false" />[m
[36m@@ -67,6 +68,7 @@[m
 [m
         <activity android:name=".ui.officer.OfficerCustomerManagementActivity" android:exported="false" />[m
         <activity android:name=".ui.officer.OfficerCreateCustomerActivity" android:exported="false" android:windowSoftInputMode="adjustResize" />[m
[32m+[m[32m        <activity android:name=".ui.officer.OfficerSavingRequestsActivity" android:exported="false" />[m
         <activity android:name=".ui.officer.OfficerOpenAccountActivity" android:exported="false" android:windowSoftInputMode="adjustResize" />[m
         <activity android:name=".ui.officer.OfficerInterestRateActivity" android:exported="false" />[m
         <activity android:name=".ui.officer.OfficerProfileActivity" android:exported="false" />[m
[1mdiff --git a/app/src/main/java/com/example/ck_mobile/ui/customer/CustomerAccountsActivity.java b/app/src/main/java/com/example/ck_mobile/ui/customer/CustomerAccountsActivity.java[m
[1mindex 3a1bccf..52107c5 100644[m
[1m--- a/app/src/main/java/com/example/ck_mobile/ui/customer/CustomerAccountsActivity.java[m
[1m+++ b/app/src/main/java/com/example/ck_mobile/ui/customer/CustomerAccountsActivity.java[m
[36m@@ -218,7 +218,7 @@[m [mpublic class CustomerAccountsActivity extends BaseSecureActivity {[m
 [m
         View btnOpenSaving = findViewById(R.id.btn_open_saving_account);[m
         if (btnOpenSaving != null) {[m
[31m-            btnOpenSaving.setOnClickListener(v -> AuthSessionHelper.showDevelopingToast(this));[m
[32m+[m[32m            btnOpenSaving.setOnClickListener(v -> startActivity(new Intent(this, SavingRequestActivity.class)));[m
         }[m
 [m
         View btnNotif = findViewById(R.id.btn_accounts_notifications);[m
[1mdiff --git a/app/src/main/java/com/example/ck_mobile/ui/officer/OfficerMainActivity.java b/app/src/main/java/com/example/ck_mobile/ui/officer/OfficerMainActivity.java[m
[1mindex 12556d8..ab6a881 100644[m
[1m--- a/app/src/main/java/com/example/ck_mobile/ui/officer/OfficerMainActivity.java[m
[1m+++ b/app/src/main/java/com/example/ck_mobile/ui/officer/OfficerMainActivity.java[m
[36m@@ -234,6 +234,12 @@[m [mpublic class OfficerMainActivity extends BaseSecureActivity {[m
         if (btnViewAllEkyc != null) btnViewAllEkyc.setOnClickListener(openEkyc);[m
         if (btnKpiEkyc != null) btnKpiEkyc.setOnClickListener(openEkyc);[m
 [m
[32m+[m[32m        View btnSavingRequests = findViewById(R.id.btn_officer_saving_requests);[m
[32m+[m[32m        if (btnSavingRequests != null) {[m
[32m+[m[32m            btnSavingRequests.setOnClickListener(v -> startActivity([m
[32m+[m[32m                    new android.content.Intent(this, OfficerSavingRequestsActivity.class)));[m
[32m+[m[32m        }[m
[32m+[m
         View btnRates = findViewById(R.id.btn_officer_interest_rates);[m
         if (btnRates != null) {[m
             btnRates.setOnClickListener(v ->[m
[1mdiff --git a/app/src/main/res/layout/activity_officer_dashboard.xml b/app/src/main/res/layout/activity_officer_dashboard.xml[m
[1mindex 8eb7461..5fe8387 100644[m
[1m--- a/app/src/main/res/layout/activity_officer_dashboard.xml[m
[1m+++ b/app/src/main/res/layout/activity_officer_dashboard.xml[m
[36m@@ -928,6 +928,18 @@[m
                 </LinearLayout>[m
             </LinearLayout>[m
 [m
[32m+[m[32m            <com.google.android.material.button.MaterialButton[m
[32m+[m[32m                android:id="@+id/btn_officer_saving_requests"[m
[32m+[m[32m                android:layout_width="match_parent"[m
[32m+[m[32m                android:layout_height="wrap_content"[m
[32m+[m[32m                android:layout_marginStart="16dp"[m
[32m+[m[32m                android:layout_marginTop="12dp"[m
[32m+[m[32m                android:layout_marginEnd="16dp"[m
[32m+[m[32m                android:text="Yêu cầu mở sổ tiết kiệm"[m
[32m+[m[32m                android:textAllCaps="false"[m
[32m+[m[32m                app:icon="@drawable/ic_account_balance_wallet_24"[m
[32m+[m[32m                app:iconGravity="textStart" />[m
[32m+[m
             <!-- eKYC Pending Queue -->[m
             <LinearLayout[m
                 android:layout_width="match_parent"[m
[1mdiff --git a/firestore.rules b/firestore.rules[m
[1mindex c97a7a9..a972f46 100644[m
[1m--- a/firestore.rules[m
[1m+++ b/firestore.rules[m
[36m@@ -1388,6 +1388,274 @@[m [mservice cloud.firestore {[m
         && data.updatedAt == request.time;[m
     }[m
 [m
[32m+[m[32m    function savingRequestPath(requestId) {[m
[32m+[m[32m      return /databases/$(database)/documents/saving_requests/$(requestId);[m
[32m+[m[32m    }[m
[32m+[m
[32m+[m[32m    function savingDepositTransactionPath(txId) {[m
[32m+[m[32m      return /databases/$(database)/documents/transactions/$(txId);[m
[32m+[m[32m    }[m
[32m+[m
[32m+[m[32m    function validOfficerSavingRequestDebitAccountUpdate(accountId) {[m
[32m+[m[32m      let txId = request.resource.data.lastTransactionId;[m
[32m+[m[32m      let tx = getAfter(savingDepositTransactionPath(txId)).data;[m
[32m+[m[32m      let requestId = tx.savingRequestId is string ? tx.savingRequestId : '__invalid__';[m
[32m+[m[32m      let requestBefore = get(savingRequestPath(requestId)).data;[m
[32m+[m[32m      let requestAfter = getAfter(savingRequestPath(requestId)).data;[m
[32m+[m[32m      let amount = requestBefore.amount;[m
[32m+[m[32m      return officer()[m
[32m+[m[32m        && resource.data.type == 'CHECKING'[m
[32m+[m[32m        && resource.data.status == 'ACTIVE'[m
[32m+[m[32m        && resource.data.ownerUid == requestBefore.ownerUid[m
[32m+[m[32m        && requestBefore.status == 'PENDING'[m
[32m+[m[32m        && requestAfter.status == 'APPROVED'[m
[32m+[m[32m        && requestBefore.sourceAccountId == accountId[m
[32m+[m[32m        && requestAfter.openedAccountId == tx.relatedAccountId[m
[32m+[m[32m        && requestAfter.transactionId == txId[m
[32m+[m[32m        && tx.txId == txId[m
[32m+[m[32m        && tx.type == 'SAVING_DEPOSIT'[m
[32m+[m[32m        && tx.accountId == accountId[m
[32m+[m[32m        && tx.ownerUid == resource.data.ownerUid[m
[32m+[m[32m        && tx.amount == amount[m
[32m+[m[32m        && tx.credit == false[m
[32m+[m[32m        && tx.status == 'SUCCESS'[m
[32m+[m[32m        && tx.balanceBefore == resource.data.balance[m
[32m+[m[32m        && tx.balanceAfter == request.resource.data.balance[m
[32m+[m[32m        && tx.availableBalanceBefore == resource.data.availableBalance[m
[32m+[m[32m        && tx.availableBalanceAfter == request.resource.data.availableBalance[m
[32m+[m[32m        && request.resource.data.balance == resource.data.balance - amount[m
[32m+[m[32m        && request.resource.data.availableBalance == resource.data.availableBalance - amount[m
[32m+[m[32m        && request.resource.data.balance >= 0[m
[32m+[m[32m        && request.resource.data.availableBalance >= 0[m
[32m+[m[32m        && request.resource.data.diff(resource.data).affectedKeys()[m
[32m+[m[32m          .hasOnly(['balance', 'availableBalance', 'lastTransactionId', 'updatedAt'])[m
[32m+[m[32m        && request.resource.data.updatedAt == request.time;[m
[32m+[m[32m    }[m
[32m+[m
[32m+[m[32m    function validOfficerSavingAccountFromRequestCreate(accountId) {[m
[32m+[m[32m      let data = request.resource.data;[m
[32m+[m[32m      let requestId = data.savingRequestId is string ? data.savingRequestId : '__invalid__';[m
[32m+[m[32m      let requestBefore = get(savingRequestPath(requestId)).data;[m
[32m+[m[32m      let requestAfter = getAfter(savingRequestPath(requestId)).data;[m
[32m+[m[32m      let rate = get(/databases/$(database)/documents/rates/$(requestBefore.rateId)).data;[m
[32m+[m[32m      let tx = getAfter(savingDepositTransactionPath(requestAfter.transactionId)).data;[m
[32m+[m[32m      return officer()[m
[32m+[m[32m        && data.keys().hasOnly([[m
[32m+[m[32m          'ownerUid', 'number', 'type', 'status', 'balance', 'annualRateBps',[m
[32m+[m[32m          'rateId', 'termMonths', 'startDate', 'maturityDate', 'savingRequestId',[m
[32m+[m[32m          'createdAt', 'updatedAt'[m
[32m+[m[32m        ])[m
[32m+[m[32m        && data.ownerUid == requestBefore.ownerUid[m
[32m+[m[32m        && data.number is string && data.number.matches('^[0-9]{12}$')[m
[32m+[m[32m        && accountId == 'acc_' + data.number[m
[32m+[m[32m        && data.type == 'SAVING'[m
[32m+[m[32m        && data.status == 'ACTIVE'[m
[32m+[m[32m        && data.balance is int && data.balance == requestBefore.amount[m
[32m+[m[32m        && data.rateId == requestBefore.rateId[m
[32m+[m[32m        && data.termMonths == requestBefore.termMonths[m
[32m+[m[32m        && data.annualRateBps == requestBefore.annualRateBps[m
[32m+[m[32m        && data.annualRateBps == rate.annualRateBps[m
[32m+[m[32m        && rate.productType == 'SAVING' && rate.active == true && rate.isDemo == true[m
[32m+[m[32m        && rate.termMonths == requestBefore.termMonths[m
[32m+[m[32m        && data.savingRequestId is string[m
[32m+[m[32m        && requestBefore.status == 'PENDING'[m
[32m+[m[32m        && requestAfter.status == 'APPROVED'[m
[32m+[m[32m        && requestAfter.openedAccountId == accountId[m
[32m+[m[32m        && requestAfter.openedAccountNumber == data.number[m
[32m+[m[32m        && requestAfter.transactionId == tx.txId[m
[32m+[m[32m        && tx.relatedAccountId == accountId[m
[32m+[m[32m        && data.startDate is timestamp[m
[32m+[m[32m        && data.maturityDate is timestamp[m
[32m+[m[32m        && data.maturityDate > data.startDate[m
[32m+[m[32m        && data.createdAt == request.time[m
[32m+[m[32m        && data.updatedAt == request.time;[m
[32m+[m[32m    }[m
[32m+[m
[32m+[m[32m    function validOfficerSavingDepositTransactionCreate(txId) {[m
[32m+[m[32m      let data = request.resource.data;[m
[32m+[m[32m      let requestId = data.savingRequestId is string ? data.savingRequestId : '__invalid__';[m
[32m+[m[32m      let requestBefore = get(savingRequestPath(requestId)).data;[m
[32m+[m[32m      let requestAfter = getAfter(savingRequestPath(requestId)).data;[m
[32m+[m[32m      let sourceBefore = get(cashAccountPath(data.accountId)).data;[m
[32m+[m[32m      let sourceAfter = getAfter(cashAccountPath(data.accountId)).data;[m
[32m+[m[32m      let saving = getAfter(cashAccountPath(data.relatedAccountId)).data;[m
[32m+[m[32m      let rate = get(/databases/$(database)/documents/rates/$(requestBefore.rateId)).data;[m
[32m+[m[32m      return officer()[m
[32m+[m[32m        && !exists(savingDepositTransactionPath(txId))[m
[32m+[m[32m        && data.keys().hasOnly([[m
[32m+[m[32m          'txId', 'ownerUid', 'actorUid', 'actorRole', 'initiatedBy', 'accountId',[m
[32m+[m[32m          'accountNumber', 'type', 'credit', 'amount', 'fee', 'status', 'description',[m
[32m+[m[32m          'balanceBefore', 'balanceAfter', 'availableBalanceBefore', 'availableBalanceAfter',[m
[32m+[m[32m          'relatedAccountId', 'savingRequestId', 'channel', 'isDemo', 'createdAt'[m
[32m+[m[32m        ])[m
[32m+[m[32m        && data.txId == txId[m
[32m+[m[32m        && requestBefore.status == 'PENDING'[m
[32m+[m[32m        && requestAfter.status == 'APPROVED'[m
[32m+[m[32m        && requestBefore.ownerUid == data.ownerUid[m
[32m+[m[32m        && requestBefore.sourceAccountId == data.accountId[m
[32m+[m[32m        && requestBefore.amount == data.amount[m
[32m+[m[32m        && requestBefore.rateId == rate.rateId[m
[32m+[m[32m        && rate.active == true && rate.isDemo == true[m
[32m+[m[32m        && rate.productType == 'SAVING'[m
[32m+[m[32m        && rate.termMonths == requestBefore.termMonths[m
[32m+[m[32m        && rate.annualRateBps == requestBefore.annualRateBps[m
[32m+[m[32m        && sourceBefore.ownerUid == data.ownerUid[m
[32m+[m[32m        && sourceBefore.type == 'CHECKING'[m
[32m+[m[32m        && sourceBefore.status == 'ACTIVE'[m
[32m+[m[32m        && sourceBefore.balance is int[m
[32m+[m[32m        && sourceBefore.availableBalance is int[m
[32m+[m[32m        && sourceBefore.balance >= data.amount[m
[32m+[m[32m        && sourceBefore.availableBalance >= data.amount[m
[32m+[m[32m        && sourceAfter.balance == sourceBefore.balance - data.amount[m
[32m+[m[32m        && sourceAfter.availableBalance == sourceBefore.availableBalance - data.amount[m
[32m+[m[32m        && sourceAfter.lastTransactionId == txId[m
[32m+[m[32m        && saving.ownerUid == data.ownerUid[m
[32m+[m[32m        && saving.type == 'SAVING'[m
[32m+[m[32m        && saving.balance == data.amount[m
[32m+[m[32m        && saving.savingRequestId == data.savingRequestId[m
[32m+[m[32m        && requestAfter.openedAccountId == data.relatedAccountId[m
[32m+[m[32m        && requestAfter.openedAccountNumber == saving.number[m
[32m+[m[32m        && requestAfter.transactionId == txId[m
[32m+[m[32m        && data.actorUid == request.auth.uid[m
[32m+[m[32m        && data.actorRole == 'OFFICER'[m
[32m+[m[32m        && data.initiatedBy == 'OFFICER'[m
[32m+[m[32m        && data.accountNumber == sourceBefore.number[m
[32m+[m[32m        && data.type == 'SAVING_DEPOSIT'[m
[32m+[m[32m        && data.credit == false[m
[32m+[m[32m        && data.amount is int && data.amount >= 100000[m
[32m+[m[32m        && data.fee == 0[m
[32m+[m[32m        && data.status == 'SUCCESS'[m
[32m+[m[32m        && data.description is string[m
[32m+[m[32m        && data.description.size() <= 200[m
[32m+[m[32m        && data.balanceBefore == sourceBefore.balance[m
[32m+[m[32m        && data.balanceAfter == sourceAfter.balance[m
[32m+[m[32m        && data.availableBalanceBefore == sourceBefore.availableBalance[m
[32m+[m[32m        && data.availableBalanceAfter == sourceAfter.availableBalance[m
[32m+[m[32m        && data.relatedAccountId is string[m
[32m+[m[32m        && data.channel == 'TDT_DEMO'[m
[32m+[m[32m        && data.isDemo == true[m
[32m+[m[32m        && data.createdAt == request.time;[m
[32m+[m[32m    }[m
[32m+[m
[32m+[m[32m    function validOfficerSavingRequestApproval(requestId) {[m
[32m+[m[32m      let before = resource.data;[m
[32m+[m[32m      let after = request.resource.data;[m
[32m+[m[32m      let sourceBefore = get(cashAccountPath(before.sourceAccountId)).data;[m
[32m+[m[32m      let sourceAfter = getAfter(cashAccountPath(before.sourceAccountId)).data;[m
[32m+[m[32m      let saving = getAfter(cashAccountPath(after.openedAccountId)).data;[m
[32m+[m[32m      let tx = getAfter(savingDepositTransactionPath(after.transactionId)).data;[m
[32m+[m[32m      let rate = get(/databases/$(database)/documents/rates/$(before.rateId)).data;[m
[32m+[m[32m      return officer()[m
[32m+[m[32m        && before.status == 'PENDING'[m
[32m+[m[32m        && after.status == 'APPROVED'[m
[32m+[m[32m        && after.diff(before).affectedKeys().hasOnly([[m
[32m+[m[32m          'status', 'reviewedBy', 'reviewedAt', 'updatedAt', 'openedAccountId', 'openedAccountNumber', 'transactionId'[m
[32m+[m[32m        ])[m
[32m+[m[32m        && after.reviewedBy == request.auth.uid[m
[32m+[m[32m        && after.reviewedAt == request.time[m
[32m+[m[32m        && after.updatedAt == request.time[m
[32m+[m[32m        && after.openedAccountId is string[m
[32m+[m[32m        && after.openedAccountNumber is string[m
[32m+[m[32m        && after.openedAccountNumber.matches('^[0-9]{12}$')[m
[32m+[m[32m        && after.transactionId is string[m
[32m+[m[32m        && sourceBefore.ownerUid == before.ownerUid[m
[32m+[m[32m        && sourceBefore.type == 'CHECKING'[m
[32m+[m[32m        && sourceBefore.status == 'ACTIVE'[m
[32m+[m[32m        && sourceBefore.balance >= before.amount[m
[32m+[m[32m        && sourceBefore.availableBalance >= before.amount[m
[32m+[m[32m        && sourceAfter.balance == sourceBefore.balance - before.amount[m
[32m+[m[32m        && sourceAfter.availableBalance == sourceBefore.availableBalance - before.amount[m
[32m+[m[32m        && sourceAfter.lastTransactionId == after.transactionId[m
[32m+[m[32m        && saving.ownerUid == before.ownerUid[m
[32m+[m[32m        && saving.type == 'SAVING'[m
[32m+[m[32m        && saving.balance == before.amount[m
[32m+[m[32m        && saving.savingRequestId == requestId[m
[32m+[m[32m        && saving.number == after.openedAccountNumber[m
[32m+[m[32m        && saving.rateId == before.rateId[m
[32m+[m[32m        && saving.annualRateBps == before.annualRateBps[m
[32m+[m[32m        && rate.annualRateBps == before.annualRateBps[m
[32m+[m[32m        && tx.txId == after.transactionId[m
[32m+[m[32m        && tx.savingRequestId == requestId[m
[32m+[m[32m        && tx.relatedAccountId == after.openedAccountId[m
[32m+[m[32m        && tx.amount == before.amount[m
[32m+[m[32m        && tx.status == 'SUCCESS'[m
[32m+[m[32m        && rate.active == true && rate.isDemo == true[m
[32m+[m[32m        && rate.productType == 'SAVING'[m
[32m+[m[32m        && rate.termMonths == before.termMonths;[m
[32m+[m[32m    }[m
[32m+[m
[32m+[m[32m    function validOfficerSavingRequestRejection() {[m
[32m+[m[32m      return officer()[m
[32m+[m[32m        && resource.data.status == 'PENDING'[m
[32m+[m[32m        && request.resource.data.status == 'REJECTED'[m
[32m+[m[32m        && request.resource.data.diff(resource.data).affectedKeys().hasOnly([[m
[32m+[m[32m          'status', 'reviewedBy', 'reviewedAt', 'updatedAt', 'rejectionReason'[m
[32m+[m[32m        ])[m
[32m+[m[32m        && request.resource.data.reviewedBy == request.auth.uid[m
[32m+[m[32m        && request.resource.data.reviewedAt == request.time[m
[32m+[m[32m        && request.resource.data.updatedAt == request.time[m
[32m+[m[32m        && request.resource.data.rejectionReason is string[m
[32m+[m[32m        && request.resource.data.rejectionReason.size() >= 5[m
[32m+[m[32m        && request.resource.data.rejectionReason.size() <= 200;[m
[32m+[m[32m    }[m
[32m+[m
[32m+[m[32m    function validOfficerSavingRequestAuditCreate(logId) {[m
[32m+[m[32m      let data = request.resource.data;[m
[32m+[m[32m      let requestId = data.savingRequestId is string ? data.savingRequestId : '__invalid__';[m
[32m+[m[32m      let requestAfter = getAfter(savingRequestPath(requestId)).data;[m
[32m+[m[32m      let saving = getAfter(cashAccountPath(requestAfter.openedAccountId)).data;[m
[32m+[m[32m      let tx = getAfter(savingDepositTransactionPath(requestAfter.transactionId)).data;[m
[32m+[m[32m      return officer()[m
[32m+[m[32m        && data.keys().hasOnly([[m
[32m+[m[32m          'logId', 'actorUid', 'actorRole', 'action', 'targetType', 'targetId',[m
[32m+[m[32m          'detail', 'before', 'after', 'createdAt', 'savingRequestId'[m
[32m+[m[32m        ])[m
[32m+[m[32m        && data.logId == logId[m
[32m+[m[32m        && data.actorUid == request.auth.uid[m
[32m+[m[32m        && data.actorRole == 'OFFICER'[m
[32m+[m[32m        && data.action == 'OPEN_SAVING_FROM_REQUEST'[m
[32m+[m[32m        && data.targetType == 'USER'[m
[32m+[m[32m        && data.targetId == saving.ownerUid[m
[32m+[m[32m        && data.savingRequestId is string[m
[32m+[m[32m        && requestAfter.status == 'APPROVED'[m
[32m+[m[32m        && requestAfter.openedAccountId == tx.relatedAccountId[m
[32m+[m[32m        && requestAfter.openedAccountNumber == saving.number[m
[32m+[m[32m        && saving.savingRequestId == data.savingRequestId[m
[32m+[m[32m        && data.detail is string && data.detail.size() <= 300[m
[32m+[m[32m        && data.before is map && data.after is map[m
[32m+[m[32m        && data.before.checkingBalance == tx.balanceBefore[m
[32m+[m[32m        && data.after.checkingBalance == tx.balanceAfter[m
[32m+[m[32m        && data.after.savingAccountId == tx.relatedAccountId[m
[32m+[m[32m        && data.after.amount == tx.amount[m
[32m+[m[32m        && data.createdAt == request.time;[m
[32m+[m[32m    }[m
[32m+[m
[32m+[m[32m    function validOfficerSavingRequestRejectionAuditCreate(logId) {[m
[32m+[m[32m      let data = request.resource.data;[m
[32m+[m[32m      let requestId = data.savingRequestId is string ? data.savingRequestId : '__invalid__';[m
[32m+[m[32m      let requestAfter = getAfter(savingRequestPath(requestId)).data;[m
[32m+[m[32m      return officer()[m
[32m+[m[32m        && data.keys().hasOnly([[m
[32m+[m[32m          'logId', 'actorUid', 'actorRole', 'action', 'targetType', 'targetId',[m
[32m+[m[32m          'detail', 'before', 'after', 'createdAt', 'savingRequestId'[m
[32m+[m[32m        ])[m
[32m+[m[32m        && data.logId == logId[m
[32m+[m[32m        && data.actorUid == request.auth.uid[m
[32m+[m[32m        && data.actorRole == 'OFFICER'[m
[32m+[m[32m        && data.action == 'REJECT_SAVING_REQUEST'[m
[32m+[m[32m        && data.targetType == 'USER'[m
[32m+[m[32m        && data.targetId == requestAfter.ownerUid[m
[32m+[m[32m        && data.savingRequestId == requestId[m
[32m+[m[32m        && requestAfter.status == 'REJECTED'[m
[32m+[m[32m        && requestAfter.reviewedBy == request.auth.uid[m
[32m+[m[32m        && requestAfter.reviewedAt == request.time[m
[32m+[m[32m        && data.detail is string && data.detail.size() >= 5 && data.detail.size() <= 200[m
[32m+[m[32m        && data.before is map && data.before.status == 'PENDING'[m
[32m+[m[32m        && data.after is map && data.after.status == 'REJECTED'[m
[32m+[m[32m        && data.after.rejectionReason == requestAfter.rejectionReason[m
[32m+[m[32m        && data.createdAt == request.time;[m
[32m+[m[32m    }[m
[32m+[m
     function validOfficerLoginLookupCreate(lookupId) {[m
       let data = request.resource.data;[m
       return officer()[m
[36m@@ -1496,19 +1764,64 @@[m [mservice cloud.firestore {[m
       allow list, update, delete: if false;[m
     }[m
 [m
[32m+[m[32m    // Customer saving requests. Funds move only in the Officer's atomic approval batch.[m
[32m+[m[32m    match /saving_requests/{requestId} {[m
[32m+[m[32m      allow create: if activeUser()[m
[32m+[m[32m        && currentUser().role == 'CUSTOMER'[m
[32m+[m[32m        && request.resource.data.keys().hasOnly([[m
[32m+[m[32m          'ownerUid', 'sourceAccountId', 'sourceAccountNumber', 'amount',[m
[32m+[m[32m          'termMonths', 'rateId', 'annualRateBps', 'status', 'createdAt', 'updatedAt'[m
[32m+[m[32m        ])[m
[32m+[m[32m        && request.resource.data.ownerUid == request.auth.uid[m
[32m+[m[32m        && request.resource.data.sourceAccountId is string[m
[32m+[m[32m        && request.resource.data.sourceAccountNumber is string[m
[32m+[m[32m        && request.resource.data.sourceAccountNumber == get(/databases/$(database)/documents/accounts/$(request.resource.data.sourceAccountId)).data.number[m
[32m+[m[32m        && request.resource.data.amount is int[m
[32m+[m[32m        && request.resource.data.amount >= 100000[m
[32m+[m[32m        && request.resource.data.termMonths in [1, 3, 6, 12][m
[32m+[m[32m        && request.resource.data.rateId is string[m
[32m+[m[32m        && request.resource.data.annualRateBps is int[m
[32m+[m[32m        && request.resource.data.status == 'PENDING'[m
[32m+[m[32m        && request.resource.data.createdAt == request.time[m
[32m+[m[32m        && request.resource.data.updatedAt == request.time[m
[32m+[m[32m        && exists(/databases/$(database)/documents/accounts/$(request.resource.data.sourceAccountId))[m
[32m+[m[32m        && get(/databases/$(database)/documents/accounts/$(request.resource.data.sourceAccountId)).data.ownerUid == request.auth.uid[m
[32m+[m[32m        && get(/databases/$(database)/documents/accounts/$(request.resource.data.sourceAccountId)).data.type == 'CHECKING'[m
[32m+[m[32m        && get(/databases/$(database)/documents/accounts/$(request.resource.data.sourceAccountId)).data.status == 'ACTIVE'[m
[32m+[m[32m        && request.resource.data.amount <= get(/databases/$(database)/documents/accounts/$(request.resource.data.sourceAccountId)).data.availableBalance[m
[32m+[m[32m        && exists(/databases/$(database)/documents/rates/$(request.resource.data.rateId))[m
[32m+[m[32m        && get(/databases/$(database)/documents/rates/$(request.resource.data.rateId)).data.productType == 'SAVING'[m
[32m+[m[32m        && get(/databases/$(database)/documents/rates/$(request.resource.data.rateId)).data.active == true[m
[32m+[m[32m        && get(/databases/$(database)/documents/rates/$(request.resource.data.rateId)).data.isDemo == true[m
[32m+[m[32m        && get(/databases/$(database)/documents/rates/$(request.resource.data.rateId)).data.termMonths == request.resource.data.termMonths[m
[32m+[m[32m        && get(/databases/$(database)/documents/rates/$(request.resource.data.rateId)).data.annualRateBps == request.resource.data.annualRateBps;[m
[32m+[m[32m      allow get, list: if officer() || (activeUser() && resource.data.ownerUid == request.auth.uid);[m
[32m+[m[32m      allow update: if request.resource.data.status == 'APPROVED'[m
[32m+[m[32m        ? validOfficerSavingRequestApproval(requestId)[m
[32m+[m[32m        : request.resource.data.status == 'REJECTED'[m
[32m+[m[32m          ? validOfficerSavingRequestRejection()[m
[32m+[m[32m          : false;[m
[32m+[m[32m      allow delete: if false;[m
[32m+[m[32m    }[m
[32m+[m
     // Root-level account documents follow the approved ERD.[m
[31m-    // Only an ACTIVE demo Checking account may change through a valid T25, T26 or T31 demo ledger pair.[m
[32m+[m[32m    // Checking updates require a valid customer ledger pair or an atomic Officer-approved savings-opening batch.[m
     match /accounts/{accountId} {[m
       allow get, list: if officer()[m
         || (activeUser() && resource.data.ownerUid == request.auth.uid);[m
[31m-      allow create: if validOfficerCheckingAccountCreate(accountId)[m
[31m-        || validOfficerSavingAccountCreate(accountId)[m
[31m-        || validOfficerMortgageAccountCreate(accountId);[m
[32m+[m[32m      allow create: if request.resource.data.type == 'CHECKING'[m
[32m+[m[32m        ? validOfficerCheckingAccountCreate(accountId)[m
[32m+[m[32m        : request.resource.data.type == 'SAVING'[m
[32m+[m[32m          ? validOfficerSavingAccountFromRequestCreate(accountId)[m
[32m+[m[32m          : request.resource.data.type == 'MORTGAGE'[m
[32m+[m[32m            ? validOfficerMortgageAccountCreate(accountId)[m
[32m+[m[32m            : false;[m
       allow delete: if false;[m
[31m-      allow update: if activeUser()[m
[32m+[m[32m      allow update: if (activeUser()[m
         && currentUser().role == 'CUSTOMER'[m
         && request.resource.data.lastTransactionId is string[m
[31m-        && validDemoCustomerAccountUpdate(accountId, request.resource.data.lastTransactionId);[m
[32m+[m[32m        && validDemoCustomerAccountUpdate(accountId, request.resource.data.lastTransactionId))[m
[32m+[m[32m        || validOfficerSavingRequestDebitAccountUpdate(accountId);[m
     }[m
 [m
     // Recipient lookup: direct get only, authenticated demo users, no collection enumeration.[m
[36m@@ -1518,11 +1831,13 @@[m [mservice cloud.firestore {[m
       allow list, update, delete: if false;[m
     }[m
 [m
[31m-    // Immutable ledger. Only narrowly validated T25/T26/T31 demo client writes are allowed; all other client mutations are denied.[m
[32m+[m[32m    // Immutable ledger. Customer demo flows and Officer-approved savings deposits use separate strict validators.[m
     match /transactions/{txId} {[m
       allow get, list: if officer()[m
         || (activeUser() && resource.data.ownerUid == request.auth.uid);[m
[31m-      allow create: if validDemoCustomerTransactionCreate(txId);[m
[32m+[m[32m      allow create: if request.resource.data.type == 'SAVING_DEPOSIT'[m
[32m+[m[32m        ? validOfficerSavingDepositTransactionCreate(txId)[m
[32m+[m[32m        : validDemoCustomerTransactionCreate(txId);[m
       allow update, delete: if false;[m
     }[m
 [m
[36m@@ -1676,8 +1991,11 @@[m [mservice cloud.firestore {[m
 [m
     match /audit_logs/{logId} {[m
       allow get, list: if officer();[m
[31m-      allow create: if validSavingRateAuditCreate(logId)[m
[31m-        || validOfficerCreateCustomerAudit(logId);[m
[32m+[m[32m      allow create: if request.resource.data.action == 'OPEN_SAVING_FROM_REQUEST'[m
[32m+[m[32m        ? validOfficerSavingRequestAuditCreate(logId)[m
[32m+[m[32m        : request.resource.data.action == 'REJECT_SAVING_REQUEST'[m
[32m+[m[32m          ? validOfficerSavingRequestRejectionAuditCreate(logId)[m
[32m+[m[32m          : validSavingRateAuditCreate(logId) || validOfficerCreateCustomerAudit(logId);[m
       allow update, delete: if false;[m
     }[m
 [m
