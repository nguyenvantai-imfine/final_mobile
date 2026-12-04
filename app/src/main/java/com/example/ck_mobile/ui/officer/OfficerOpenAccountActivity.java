package com.example.ck_mobile.ui.officer;

import android.app.AlertDialog;
import android.os.Bundle;
import android.text.InputType;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.example.ck_mobile.model.BankAccount;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.example.ck_mobile.utils.FinancialCalculator;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.WriteBatch;

import java.security.SecureRandom;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class OfficerOpenAccountActivity extends BaseSecureActivity {
    public static final String EXTRA_CUSTOMER_UID = "extra_customer_uid";
    public static final String EXTRA_CUSTOMER_NAME = "extra_customer_name";
    public static final String EXTRA_CUSTOMER_EMAIL = "extra_customer_email";

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int[] SAVING_TERMS_MONTHS = {1, 3, 6, 12, 24};
    private static final int[] MORTGAGE_TERMS_YEARS = {5, 10, 15, 20};

    private String customerUid;
    private String customerName;
    private String customerEmail;

    private RadioGroup typeGroup;
    private RadioButton rbSaving;
    private RadioButton rbMortgage;
    private TextView amountLabel;
    private EditText amountInput;
    private TextView termLabel;
    private Spinner termSpinner;
    private EditText rateInput;
    private MaterialButton submitButton;
    private boolean submitting;

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_OFFICER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        customerUid = getIntent().getStringExtra(EXTRA_CUSTOMER_UID);
        customerName = getIntent().getStringExtra(EXTRA_CUSTOMER_NAME);
        customerEmail = getIntent().getStringExtra(EXTRA_CUSTOMER_EMAIL);

        if (customerUid == null || customerUid.trim().isEmpty()) {
            Toast.makeText(this, "Không xác định được khách hàng.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        buildForm();
    }

    private void buildForm() {
        int pad = dp(20);
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);
        root.setBackgroundColor(0xFFF5F7FA);
        scroll.addView(root);
        setContentView(scroll);

        TextView title = new TextView(this);
        title.setText("Mở tài khoản sản phẩm");
        title.setTextSize(22);
        title.setTextColor(0xFF142B4A);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(title);

        TextView customerInfo = new TextView(this);
        String nameLabel = (customerName == null || customerName.trim().isEmpty()) ? customerUid : customerName;
        String infoText = "Khách hàng: " + nameLabel
                + (customerEmail != null && !customerEmail.trim().isEmpty() ? " (" + customerEmail + ")" : "");
        customerInfo.setText(infoText);
        customerInfo.setTextSize(14);
        customerInfo.setTextColor(0xFF3A4B63);
        customerInfo.setPadding(0, dp(6), 0, dp(16));
        root.addView(customerInfo);

        TextView typeTitle = label(root, "Loại tài khoản");
        typeTitle.setPadding(0, 0, 0, dp(6));

        typeGroup = new RadioGroup(this);
        typeGroup.setOrientation(RadioGroup.HORIZONTAL);
        rbSaving = new RadioButton(this);
        rbSaving.setText("Tiết kiệm");
        rbSaving.setId(android.view.View.generateViewId());
        rbMortgage = new RadioButton(this);
        rbMortgage.setText("Thế chấp");
        rbMortgage.setId(android.view.View.generateViewId());
        typeGroup.addView(rbSaving);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mp.leftMargin = dp(20);
        typeGroup.addView(rbMortgage, mp);
        root.addView(typeGroup);

        amountLabel = label(root, "Số tiền gửi ban đầu (VNĐ)");
        amountInput = field(root, "Ví dụ: 10000000", InputType.TYPE_CLASS_NUMBER);

        termLabel = label(root, "Kỳ hạn gửi");
        termSpinner = new Spinner(this);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.bottomMargin = dp(12);
        root.addView(termSpinner, sp);

        label(root, "Lãi suất (%/năm)");
        rateInput = field(root, "Ví dụ: 5.8", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);

        submitButton = new MaterialButton(this);
        submitButton.setText("Mở tài khoản");
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, dp(52));
        bp.topMargin = dp(16);
        root.addView(submitButton, bp);
        submitButton.setOnClickListener(v -> openAccount());

        Button cancel = new Button(this);
        cancel.setText("Quay lại");
        root.addView(cancel);
        cancel.setOnClickListener(v -> finish());

        typeGroup.setOnCheckedChangeListener((group, checkedId) -> updateMode(checkedId == rbSaving.getId()));
        rbSaving.setChecked(true);
    }

    private void updateMode(boolean saving) {
        if (saving) {
            amountLabel.setText("Số tiền gửi ban đầu (VNĐ)");
            amountInput.setHint("Ví dụ: 10000000");
            termLabel.setText("Kỳ hạn gửi (tháng)");
            String[] items = new String[SAVING_TERMS_MONTHS.length];
            for (int i = 0; i < SAVING_TERMS_MONTHS.length; i++) {
                items[i] = SAVING_TERMS_MONTHS[i] + " tháng";
            }
            ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, items);
            termSpinner.setAdapter(adapter);
            termSpinner.setSelection(2); // 6 tháng
            rateInput.setText("5.8");
        } else {
            amountLabel.setText("Số tiền vay gốc (VNĐ)");
            amountInput.setHint("Ví dụ: 500000000");
            termLabel.setText("Thời hạn vay (năm)");
            String[] items = new String[MORTGAGE_TERMS_YEARS.length];
            for (int i = 0; i < MORTGAGE_TERMS_YEARS.length; i++) {
                items[i] = MORTGAGE_TERMS_YEARS[i] + " năm";
            }
            ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, items);
            termSpinner.setAdapter(adapter);
            termSpinner.setSelection(1); // 10 năm
            rateInput.setText("9.8");
        }
    }

    private void openAccount() {
        if (submitting) return;
        boolean saving = rbSaving.isChecked();

        long amount;
        try {
            amount = Long.parseLong(value(amountInput).replaceAll("[.,\\s]", ""));
        } catch (NumberFormatException e) {
            Toast.makeText(this, "Số tiền không hợp lệ.", Toast.LENGTH_LONG).show();
            return;
        }
        long minAmount = saving ? 100_000L : 1_000_000L;
        if (amount < minAmount) {
            Toast.makeText(this, "Số tiền tối thiểu là " + FinancialCalculator.formatVnd(minAmount), Toast.LENGTH_LONG).show();
            return;
        }

        double ratePercent;
        try {
            ratePercent = Double.parseDouble(value(rateInput).replace(',', '.'));
        } catch (NumberFormatException e) {
            Toast.makeText(this, "Lãi suất không hợp lệ.", Toast.LENGTH_LONG).show();
            return;
        }
        int annualRateBps = (int) Math.round(ratePercent * 100.0);
        if (annualRateBps < 1 || annualRateBps > 3000) {
            Toast.makeText(this, "Lãi suất phải từ 0.01% đến 30%/năm.", Toast.LENGTH_LONG).show();
            return;
        }

        String actorUid = FirebaseAuth.getInstance().getUid();
        if (actorUid == null || actorUid.trim().isEmpty()) {
            Toast.makeText(this, "Phiên đăng nhập Officer không hợp lệ.", Toast.LENGTH_LONG).show();
            return;
        }

        int pos = Math.max(0, termSpinner.getSelectedItemPosition());
        int termMonths = saving ? SAVING_TERMS_MONTHS[pos] : MORTGAGE_TERMS_YEARS[pos] * 12;
        int termYears = saving ? 0 : MORTGAGE_TERMS_YEARS[pos];

        Date now = new Date();
        Calendar cal = Calendar.getInstance();
        cal.setTime(now);
        cal.add(Calendar.MONTH, termMonths);
        Timestamp startTs = new Timestamp(now);
        Timestamp maturityTs = new Timestamp(cal.getTime());

        String accountNumber = generateAccountNumber();
        String accountId = "acc_" + accountNumber;
        String type = saving ? BankAccount.TYPE_SAVING : BankAccount.TYPE_MORTGAGE;

        setSubmitting(true);
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        WriteBatch batch = db.batch();

        DocumentReference accountRef = db.collection("accounts").document(accountId);
        Map<String, Object> accountData = new HashMap<>();
        accountData.put("ownerUid", customerUid);
        accountData.put("number", accountNumber);
        accountData.put("type", type);
        accountData.put("status", "ACTIVE");
        accountData.put("balance", amount);
        accountData.put("annualRateBps", annualRateBps);
        accountData.put("termMonths", termMonths);
        accountData.put("startDate", startTs);
        accountData.put("maturityDate", maturityTs);
        accountData.put("createdAt", FieldValue.serverTimestamp());
        accountData.put("updatedAt", FieldValue.serverTimestamp());
        if (!saving) {
            accountData.put("loanAmount", amount);
            accountData.put("outstandingPrincipal", amount);
            accountData.put("termYears", termYears);
        }
        batch.set(accountRef, accountData);

        DocumentReference auditRef = db.collection("audit_logs").document();
        Map<String, Object> after = new HashMap<>();
        after.put("accountNumber", accountNumber);
        after.put("type", type);
        after.put("amount", amount);
        after.put("annualRateBps", annualRateBps);
        after.put("termMonths", termMonths);

        Map<String, Object> auditData = new HashMap<>();
        auditData.put("logId", auditRef.getId());
        auditData.put("actorUid", actorUid);
        auditData.put("actorRole", AuthSessionHelper.ROLE_OFFICER);
        auditData.put("action", "OPEN_CUSTOMER_ACCOUNT");
        auditData.put("targetType", "USER");
        auditData.put("targetId", customerUid);
        auditData.put("detail", "Officer opened " + type + " account for customer.");
        auditData.put("before", new HashMap<String, Object>());
        auditData.put("after", after);
        auditData.put("createdAt", FieldValue.serverTimestamp());
        batch.set(auditRef, auditData);

        batch.commit()
                .addOnSuccessListener(unused -> {
                    if (isFinishing() || isDestroyed()) return;
                    setSubmitting(false);
                    String typeLabel = saving ? "Tài khoản tiết kiệm" : "Tài khoản thế chấp";
                    String termText = saving ? (termMonths + " tháng") : (termYears + " năm");
                    new AlertDialog.Builder(this)
                            .setTitle("Mở tài khoản thành công")
                            .setMessage("Loại: " + typeLabel
                                    + "\nSố tài khoản: " + accountNumber
                                    + "\nSố tiền: " + FinancialCalculator.formatVnd(amount)
                                    + "\nKỳ hạn: " + termText
                                    + String.format(Locale.US, "\nLãi suất: %.2f%%/năm", annualRateBps / 100.0))
                            .setCancelable(false)
                            .setPositiveButton("Xong", (dialog, which) -> finish())
                            .show();
                })
                .addOnFailureListener(error -> {
                    if (isFinishing() || isDestroyed()) return;
                    setSubmitting(false);
                    Toast.makeText(this, "Không thể mở tài khoản: " + error.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    private TextView label(LinearLayout root, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(13);
        tv.setTextColor(0xFF142B4A);
        tv.setTypeface(null, android.graphics.Typeface.BOLD);
        tv.setPadding(0, dp(8), 0, dp(4));
        root.addView(tv);
        return tv;
    }

    private EditText field(LinearLayout root, String hint, int inputType) {
        EditText edit = new EditText(this);
        edit.setSingleLine(true);
        edit.setHint(hint);
        edit.setInputType(inputType);
        edit.setTextSize(15);
        edit.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.bottomMargin = dp(10);
        root.addView(edit, p);
        return edit;
    }

    private String generateAccountNumber() {
        StringBuilder sb = new StringBuilder(12);
        for (int i = 0; i < 12; i++) {
            sb.append(RANDOM.nextInt(10));
        }
        return sb.toString();
    }

    private void setSubmitting(boolean active) {
        submitting = active;
        if (submitButton != null) {
            submitButton.setEnabled(!active);
            submitButton.setText(active ? "Đang mở tài khoản..." : "Mở tài khoản");
        }
    }

    private String value(EditText edit) {
        return edit.getText() == null ? "" : edit.getText().toString().trim();
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
