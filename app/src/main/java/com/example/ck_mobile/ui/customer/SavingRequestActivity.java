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
