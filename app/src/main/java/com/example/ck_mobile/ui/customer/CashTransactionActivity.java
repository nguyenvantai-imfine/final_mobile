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

import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;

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

            // T35 replaces external payment gateways with Firestore-driven demo providers.
            View vnpay = findViewById(R.id.method_vnpay);
            View stripe = findViewById(R.id.method_stripe);
            if (vnpay != null) vnpay.setVisibility(View.GONE);
            if (stripe != null) stripe.setVisibility(View.GONE);
            View internalMethod = findViewById(R.id.method_internal);
            if (internalMethod != null) {
                setNestedText(internalMethod,
                        "Nạp tiền qua kênh mô phỏng",
                        "Chọn nhà cung cấp demo; không kết nối cổng thanh toán bên ngoài.");
                internalMethod.setOnClickListener(v -> validateAndContinue());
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
            if (amountInWords != null) amountInWords.setText("Số dư khả dụng được kiểm tra lại trước khi cập nhật.");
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
            Toast.makeText(this, "Số dư khả dụng không đủ để rút tiền.", Toast.LENGTH_LONG).show();
            return;
        }

        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            finish();
            return;
        }

        if ("DEPOSIT".equals(transactionType)) {
            Intent gatewayIntent = new Intent(this, PaymentGatewayActivity.class);
            gatewayIntent.putExtra(CashTransactionOtpActivity.EXTRA_ACCOUNT_ID, checkingAccount.getAccountId());
            gatewayIntent.putExtra(CashTransactionOtpActivity.EXTRA_ACCOUNT_NUMBER, checkingAccount.getAccountNumber());
            gatewayIntent.putExtra(CashTransactionOtpActivity.EXTRA_AMOUNT, amount);
            startActivity(gatewayIntent);
            return;
        }

        Intent intent = new Intent(this, CashTransactionOtpActivity.class);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_ACCOUNT_ID, checkingAccount.getAccountId());
        intent.putExtra(CashTransactionOtpActivity.EXTRA_ACCOUNT_NUMBER, checkingAccount.getAccountNumber());
        intent.putExtra(CashTransactionOtpActivity.EXTRA_TYPE, transactionType);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_AMOUNT, amount);
        startActivity(intent);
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

    private String maskAccountNumber(String value) {
        if (value == null) return "••••";
        String digits = value.replaceAll("\\s+", "");
        return digits.length() <= 4 ? digits : "•••• " + digits.substring(digits.length() - 4);
    }

    private String formatVnd(long amount) {
        return NumberFormat.getNumberInstance(new Locale("vi", "VN")).format(amount) + " đ";
    }

}
