package com.example.ck_mobile.ui.customer;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.example.ck_mobile.R;
import com.example.ck_mobile.model.BankAccount;
import com.example.ck_mobile.repository.AccountRepository;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.functions.FirebaseFunctions;

import java.text.NumberFormat;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class CashTransactionActivity extends BaseSecureActivity {
    public static final String EXTRA_TYPE = "cash_transaction_type";
    public static final String EXTRA_ACCOUNT_ID = "cash_account_id";

    private String transactionType;
    private String requestedAccountId;
    private BankAccount checkingAccount;
    private AccountRepository accountRepository;
    private MaterialButton continueButton;
    private TextView depositAmountView;
    private EditText withdrawAmountInput;
    private TextView withdrawBalanceView;
    private TextView withdrawTotalView;
    private long depositAmount = 100_000L;

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_CUSTOMER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        transactionType = getIntent().getStringExtra(EXTRA_TYPE);
        requestedAccountId = getIntent().getStringExtra(EXTRA_ACCOUNT_ID);
        if (!"DEPOSIT".equals(transactionType) && !"WITHDRAW".equals(transactionType)) {
            Toast.makeText(this, "Loại giao dịch không hợp lệ.", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        setContentView("DEPOSIT".equals(transactionType)
                ? R.layout.activity_deposit_money : R.layout.activity_withdraw_money);
        accountRepository = new AccountRepository();
        bindForm();
        loadCheckingAccount();
    }

    private void bindForm() {
        continueButton = findViewById(R.id.btn_continue);
        if (continueButton != null) continueButton.setOnClickListener(v -> validateAndContinue());

        if ("DEPOSIT".equals(transactionType)) {
            depositAmountView = findViewById(R.id.display_amount);
            if (depositAmountView != null) {
                depositAmountView.setText(formatVnd(depositAmount));
                depositAmountView.setOnClickListener(v -> showAmountDialog());
            }
            bindAmountChip(R.id.chip_100k, 100_000L);
            bindAmountChip(R.id.chip_500k, 500_000L);
            bindAmountChip(R.id.chip_1m, 1_000_000L);
            bindAmountChip(R.id.chip_5m, 5_000_000L);

            // T25 is a demo ledger flow. External payment gateways are reserved for T35.
            View vnpay = findViewById(R.id.method_vnpay);
            View stripe = findViewById(R.id.method_stripe);
            if (vnpay != null) vnpay.setVisibility(View.GONE);
            if (stripe != null) stripe.setVisibility(View.GONE);
            View internalMethod = findViewById(R.id.method_internal);
            if (internalMethod != null) {
                setNestedText(internalMethod,
                        "Nạp tiền mô phỏng",
                        "Chỉ thay đổi sổ cái của tài khoản demo sau khi OTP hợp lệ.");
                internalMethod.setOnClickListener(v ->
                        Toast.makeText(this,
                                "T25 ghi nhận nạp tiền mô phỏng trên tài khoản demo. VNPay/Stripe thuộc T35.",
                                Toast.LENGTH_LONG).show());
            }
            View clear = findViewById(R.id.btn_clear_amount);
            if (clear != null) clear.setOnClickListener(v -> updateDepositAmount(0));
            View drawer = findViewById(R.id.account_drawer);
            if (drawer != null) drawer.setVisibility(View.GONE);
            View selector = findViewById(R.id.account_selector);
            if (selector != null) selector.setOnClickListener(v ->
                    Toast.makeText(this, "T25 hiện hỗ trợ tài khoản Checking.", Toast.LENGTH_SHORT).show());
        } else {
            withdrawAmountInput = findViewById(R.id.withdraw_input);
            withdrawBalanceView = findViewById(R.id.display_balance);
            withdrawTotalView = findViewById(R.id.cta_total_display);
            if (withdrawAmountInput != null) {
                withdrawAmountInput.setInputType(InputType.TYPE_CLASS_NUMBER);
                withdrawAmountInput.addTextChangedListener(new TextWatcher() {
                    @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                    @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                        updateWithdrawTotal(s == null ? "" : s.toString());
                    }
                    @Override public void afterTextChanged(Editable s) {}
                });
            }
            bindWithdrawChip(R.id.pill_500k, 500_000L);
            bindWithdrawChip(R.id.pill_1m, 1_000_000L);
            bindWithdrawChip(R.id.pill_2m, 2_000_000L);
            bindWithdrawChip(R.id.pill_5m, 5_000_000L);
            View withdrawAll = findViewById(R.id.btn_withdraw_all);
            if (withdrawAll != null) withdrawAll.setOnClickListener(v -> {
                if (checkingAccount != null && withdrawAmountInput != null) {
                    withdrawAmountInput.setText(String.valueOf((long) checkingAccount.getBalance()));
                }
            });
            View methodAtm = findViewById(R.id.method_atm);
            if (methodAtm != null) methodAtm.setVisibility(View.GONE);
            View methodCard = findViewById(R.id.method_card);
            if (methodCard != null) {
                setNestedText(methodCard,
                        "Rút tiền mô phỏng",
                        "DEMO",
                        "Ghi nợ tài khoản demo sau OTP; không chi trả ra thẻ.",
                        "Chưa kết nối thẻ hoặc ATM thật.");
            }
            View accountSheet = findViewById(R.id.account_sheet);
            if (accountSheet != null) accountSheet.setVisibility(View.GONE);
            View sheetAccount2 = findViewById(R.id.sheet_account_2);
            if (sheetAccount2 != null) sheetAccount2.setVisibility(View.GONE);
            View accountCard = findViewById(R.id.account_card);
            if (accountCard != null) accountCard.setOnClickListener(v ->
                    Toast.makeText(this, "T25 hiện hỗ trợ tài khoản Checking.", Toast.LENGTH_SHORT).show());
        }
    }

    private void bindAmountChip(int viewId, long amount) {
        View chip = findViewById(viewId);
        if (chip != null) chip.setOnClickListener(v -> updateDepositAmount(amount));
    }

    private void bindWithdrawChip(int viewId, long amount) {
        View chip = findViewById(viewId);
        if (chip != null) chip.setOnClickListener(v -> {
            if (withdrawAmountInput != null) withdrawAmountInput.setText(String.valueOf(amount));
        });
    }

    private void loadCheckingAccount() {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            finish();
            return;
        }
        accountRepository.getCustomerAccounts(user.getUid(), new AccountRepository.AccountsCallback() {
            @Override
            public void onSuccess(List<BankAccount> accounts) {
                if (isFinishing() || isDestroyed()) return;
                checkingAccount = null;
                if (accounts != null) {
                    for (BankAccount account : accounts) {
                        if (BankAccount.TYPE_CHECKING.equalsIgnoreCase(account.getAccountType())
                                && (requestedAccountId == null || requestedAccountId.equals(account.getAccountId()))) {
                            checkingAccount = account;
                            break;
                        }
                    }
                }
                if (checkingAccount == null) {
                    Toast.makeText(CashTransactionActivity.this,
                            "Không tìm thấy tài khoản Checking phù hợp.", Toast.LENGTH_LONG).show();
                    finish();
                    return;
                }
                bindAccount();
            }

            @Override
            public void onError(String message) {
                if (!isFinishing() && !isDestroyed()) {
                    Toast.makeText(CashTransactionActivity.this, message, Toast.LENGTH_LONG).show();
                    finish();
                }
            }
        });
    }

    private void bindAccount() {
        String maskedNumber = maskAccountNumber(checkingAccount.getAccountNumber());
        if ("DEPOSIT".equals(transactionType)) {
            TextView title = findViewById(R.id.selected_account_title);
            TextView meta = findViewById(R.id.selected_account_meta);
            if (title != null) title.setText("Tài khoản thanh toán");
            if (meta != null) meta.setText("Checking • " + maskedNumber + " • Demo");
        } else {
            if (withdrawBalanceView != null) {
                withdrawBalanceView.setText(formatVnd((long) checkingAccount.getBalance()));
            }
            TextView amountInWords = findViewById(R.id.amount_in_words);
            if (amountInWords != null) amountInWords.setText("Số dư khả dụng được kiểm tra lại phía máy chủ.");
        }
    }

    private void updateDepositAmount(long amount) {
        depositAmount = amount;
        if (depositAmountView != null) {
            depositAmountView.setText(amount > 0 ? formatVnd(amount) : "Nhập số tiền");
        }
    }

    private void showAmountDialog() {
        EditText amountInput = new EditText(this);
        amountInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        amountInput.setSingleLine(true);
        amountInput.setHint("Số tiền VND");
        new AlertDialog.Builder(this)
                .setTitle("Nhập số tiền nạp")
                .setView(amountInput)
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Xác nhận", (dialog, which) -> {
                    String value = amountInput.getText() == null ? "" : amountInput.getText().toString().trim();
                    try {
                        updateDepositAmount(value.isEmpty() ? 0 : Long.parseLong(value));
                    } catch (NumberFormatException error) {
                        Toast.makeText(this, "Số tiền không hợp lệ.", Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }

    private void updateWithdrawTotal(String raw) {
        if (withdrawTotalView == null) return;
        try {
            long value = raw.trim().isEmpty() ? 0 : Long.parseLong(raw.trim());
            withdrawTotalView.setText(formatVnd(value));
        } catch (NumberFormatException error) {
            withdrawTotalView.setText("—");
        }
    }

    private void validateAndContinue() {
        if (checkingAccount == null) {
            Toast.makeText(this, "Tài khoản đang được tải. Vui lòng thử lại.", Toast.LENGTH_SHORT).show();
            return;
        }
        long amount;
        try {
            if ("DEPOSIT".equals(transactionType)) {
                amount = depositAmount;
            } else {
                String raw = withdrawAmountInput == null || withdrawAmountInput.getText() == null
                        ? "" : withdrawAmountInput.getText().toString().trim();
                amount = raw.isEmpty() ? 0 : Long.parseLong(raw);
            }
        } catch (NumberFormatException error) {
            Toast.makeText(this, "Số tiền không hợp lệ.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (amount <= 0) {
            Toast.makeText(this, "Vui lòng nhập số tiền nguyên dương.", Toast.LENGTH_SHORT).show();
            return;
        }
        if ("WITHDRAW".equals(transactionType) && amount > checkingAccount.getBalance()) {
            Toast.makeText(this, "Số dư khả dụng trên màn hình không đủ. Máy chủ sẽ kiểm tra lại khi xác nhận.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        if (continueButton != null) continueButton.setEnabled(false);
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            finish();
            return;
        }
        db.collection("users").document(user.getUid()).get()
                .addOnSuccessListener(profile -> {
                    if (isFinishing() || isDestroyed()) return;
                    String phone = toE164(profile.getString("phone"));
                    if (phone.isEmpty()) {
                        enableContinue();
                        Toast.makeText(this, "Hồ sơ chưa có số điện thoại hợp lệ để nhận OTP.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    String authPhone = toE164(user.getPhoneNumber());
                    if (!authPhone.isEmpty() && !authPhone.equals(phone)) {
                        enableContinue();
                        Toast.makeText(this,
                                "Số điện thoại Firebase Auth không khớp hồ sơ. Cần xử lý liên kết số điện thoại trước khi giao dịch.",
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    boolean needsPhoneLink = authPhone.isEmpty();
                    if (needsPhoneLink) {
                        launchOtp(phone, amount, null, true);
                    } else {
                        createChallengeAndLaunch(phone, amount);
                    }
                })
                .addOnFailureListener(error -> {
                    enableContinue();
                    Toast.makeText(this, "Không đọc được số điện thoại hồ sơ. Vui lòng thử lại.", Toast.LENGTH_LONG).show();
                });
    }

    private void createChallengeAndLaunch(String phone, long amount) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("accountId", checkingAccount.getAccountId());
        payload.put("type", transactionType);
        payload.put("amount", amount);
        FirebaseFunctions.getInstance("asia-southeast1")
                .getHttpsCallable("createCashTransactionChallenge")
                .call(payload)
                .addOnSuccessListener(result -> {
                    if (isFinishing() || isDestroyed()) return;
                    Object data = result.getData();
                    if (!(data instanceof Map)) {
                        enableContinue();
                        Toast.makeText(this, "Phản hồi tạo OTP không hợp lệ.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    Map<?, ?> response = (Map<?, ?>) data;
                    String challengeId = response.get("challengeId") == null
                            ? null : String.valueOf(response.get("challengeId"));
                    String serverPhone = response.get("phoneNumber") == null
                            ? null : String.valueOf(response.get("phoneNumber"));
                    if (challengeId == null || !phone.equals(serverPhone)) {
                        enableContinue();
                        Toast.makeText(this, "Số điện thoại OTP không khớp hồ sơ.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    launchOtp(phone, amount, challengeId, false);
                })
                .addOnFailureListener(error -> {
                    enableContinue();
                    Toast.makeText(this, readableFunctionError(error), Toast.LENGTH_LONG).show();
                });
    }

    private void launchOtp(String phone, long amount, @Nullable String challengeId, boolean needsPhoneLink) {
        Intent intent = new Intent(this, CashTransactionOtpActivity.class);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_ACCOUNT_ID, checkingAccount.getAccountId());
        intent.putExtra(CashTransactionOtpActivity.EXTRA_ACCOUNT_NUMBER, checkingAccount.getAccountNumber());
        intent.putExtra(CashTransactionOtpActivity.EXTRA_TYPE, transactionType);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_AMOUNT, amount);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_PHONE, phone);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_CHALLENGE_ID, challengeId);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_NEEDS_PHONE_LINK, needsPhoneLink);
        startActivity(intent);
        enableContinue();
    }


    private void setNestedText(View root, String... values) {
        java.util.ArrayList<TextView> textViews = new java.util.ArrayList<>();
        collectTextViews(root, textViews);
        for (int i = 0; i < textViews.size() && i < values.length; i++) {
            textViews.get(i).setText(values[i]);
        }
    }

    private void collectTextViews(View view, java.util.List<TextView> result) {
        if (view instanceof TextView) {
            result.add((TextView) view);
            return;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                collectTextViews(group.getChildAt(i), result);
            }
        }
    }

    private void enableContinue() {
        if (continueButton != null) continueButton.setEnabled(true);
    }

    private String toE164(String raw) {
        if (raw == null) return "";
        String value = raw.trim().replaceAll("[\\s\\-().]", "");
        if (value.startsWith("0")) value = "+84" + value.substring(1);
        else if (value.startsWith("84")) value = "+" + value;
        return value.matches("^\\+84\\d{9,10}$") ? value : "";
    }

    private String maskAccountNumber(String value) {
        if (value == null) return "••••";
        String digits = value.replaceAll("\\s+", "");
        return digits.length() <= 4 ? digits : "•••• " + digits.substring(digits.length() - 4);
    }

    private String formatVnd(long amount) {
        return NumberFormat.getNumberInstance(new Locale("vi", "VN")).format(amount) + " đ";
    }

    private String readableFunctionError(Exception error) {
        String message = error == null ? "" : error.getMessage();
        if (message == null || message.trim().isEmpty()) return "Không thể khởi tạo giao dịch. Vui lòng thử lại.";
        return message.replace("INTERNAL: ", "").replace("FAILED_PRECONDITION: ", "");
    }
}
