package com.example.ck_mobile.ui.customer;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.example.ck_mobile.R;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;

import java.text.NumberFormat;
import java.util.Locale;

public class CashTransactionReceiptActivity extends BaseSecureActivity {
    public static final String EXTRA_TRANSACTION_ID = "cash_receipt_transaction_id";
    public static final String EXTRA_TYPE = "cash_receipt_type";
    public static final String EXTRA_AMOUNT = "cash_receipt_amount";
    public static final String EXTRA_BALANCE_BEFORE = "cash_receipt_balance_before";
    public static final String EXTRA_BALANCE_AFTER = "cash_receipt_balance_after";
    public static final String EXTRA_ACCOUNT_ID = "cash_receipt_account_id";
    public static final String EXTRA_ACCOUNT_NUMBER = "cash_receipt_account_number";

    private String type;
    private String accountId;
    private long amount;

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_CUSTOMER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_cash_transaction_receipt);

        type = getIntent().getStringExtra(EXTRA_TYPE);
        accountId = getIntent().getStringExtra(EXTRA_ACCOUNT_ID);
        amount = getIntent().getLongExtra(EXTRA_AMOUNT, 0);
        long balanceBefore = getIntent().getLongExtra(EXTRA_BALANCE_BEFORE, 0);
        long balanceAfter = getIntent().getLongExtra(EXTRA_BALANCE_AFTER, 0);
        String transactionId = getIntent().getStringExtra(EXTRA_TRANSACTION_ID);
        String accountNumber = getIntent().getStringExtra(EXTRA_ACCOUNT_NUMBER);

        boolean deposit = "DEPOSIT".equals(type);
        TextView status = findViewById(R.id.tv_cash_receipt_status);
        TextView title = findViewById(R.id.tv_cash_receipt_type);
        TextView amountView = findViewById(R.id.tv_cash_receipt_amount);
        TextView reference = findViewById(R.id.tv_cash_receipt_reference);
        TextView account = findViewById(R.id.tv_cash_receipt_account);
        TextView before = findViewById(R.id.tv_cash_receipt_balance_before);
        TextView after = findViewById(R.id.tv_cash_receipt_balance_after);
        TextView demoNotice = findViewById(R.id.tv_cash_receipt_demo_notice);

        if (status != null) status.setText("GIAO DỊCH THÀNH CÔNG");
        if (title != null) title.setText(deposit ? "Nạp tiền demo" : "Rút tiền demo");
        if (amountView != null) amountView.setText((deposit ? "+" : "−") + formatVnd(amount));
        if (reference != null) reference.setText(transactionId == null ? "—" : transactionId);
        if (account != null) account.setText(maskAccount(accountNumber));
        if (before != null) before.setText(formatVnd(balanceBefore));
        if (after != null) after.setText(formatVnd(balanceAfter));
        if (demoNotice != null) demoNotice.setText(
                "Giao dịch mô phỏng trên tài khoản demo. Chưa thực hiện thanh toán hoặc chi trả qua ngân hàng/cổng bên ngoài.");

        Button home = findViewById(R.id.btn_cash_receipt_home);
        Button again = findViewById(R.id.btn_cash_receipt_again);
        if (home != null) home.setOnClickListener(v -> {
            Intent intent = new Intent(this, CustomerMainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(intent);
            finish();
        });
        if (again != null) again.setOnClickListener(v -> {
            Intent intent = new Intent(this, CashTransactionActivity.class);
            intent.putExtra(CashTransactionActivity.EXTRA_TYPE, type);
            intent.putExtra(CashTransactionActivity.EXTRA_ACCOUNT_ID, accountId);
            startActivity(intent);
            finish();
        });
    }

    private String formatVnd(long value) {
        return NumberFormat.getNumberInstance(new Locale("vi", "VN")).format(value) + " đ";
    }

    private String maskAccount(String raw) {
        if (raw == null || raw.trim().isEmpty()) return "Tài khoản Checking";
        String digits = raw.replaceAll("\\s+", "");
        return "Checking • •••• " + (digits.length() <= 4 ? digits : digits.substring(digits.length() - 4));
    }
}
