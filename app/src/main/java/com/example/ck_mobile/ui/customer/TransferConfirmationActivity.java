package com.example.ck_mobile.ui.customer;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.example.ck_mobile.R;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseUser;

import java.text.NumberFormat;
import java.util.Locale;
import java.util.UUID;

public class TransferConfirmationActivity extends BaseSecureActivity {
    public static final String EXTRA_SOURCE_ACCOUNT_ID = "t26_confirm_source_id";
    public static final String EXTRA_SOURCE_ACCOUNT_NUMBER = "t26_confirm_source_number";
    public static final String EXTRA_SOURCE_BALANCE = "t26_confirm_source_balance";
    public static final String EXTRA_RECIPIENT_UID = "t26_confirm_recipient_uid";
    public static final String EXTRA_RECIPIENT_ACCOUNT_ID = "t26_confirm_recipient_id";
    public static final String EXTRA_RECIPIENT_ACCOUNT_NUMBER = "t26_confirm_recipient_number";
    public static final String EXTRA_RECIPIENT_NAME = "t26_confirm_recipient_name";
    public static final String EXTRA_AMOUNT = "t26_confirm_amount";
    public static final String EXTRA_DESCRIPTION = "t26_confirm_description";

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_CUSTOMER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_transaction_confirmation);

        String sourceId = getIntent().getStringExtra(EXTRA_SOURCE_ACCOUNT_ID);
        String sourceNumber = getIntent().getStringExtra(EXTRA_SOURCE_ACCOUNT_NUMBER);
        String recipientUid = getIntent().getStringExtra(EXTRA_RECIPIENT_UID);
        String recipientId = getIntent().getStringExtra(EXTRA_RECIPIENT_ACCOUNT_ID);
        String recipientNumber = getIntent().getStringExtra(EXTRA_RECIPIENT_ACCOUNT_NUMBER);
        String recipientName = getIntent().getStringExtra(EXTRA_RECIPIENT_NAME);
        String description = getIntent().getStringExtra(EXTRA_DESCRIPTION);
        long amount = getIntent().getLongExtra(EXTRA_AMOUNT, 0L);
        long availableBalance = getIntent().getLongExtra(EXTRA_SOURCE_BALANCE, 0L);

        if (isBlank(sourceId) || isBlank(sourceNumber) || isBlank(recipientUid)
                || isBlank(recipientId) || isBlank(recipientNumber)
                || isBlank(recipientName) || amount <= 0) {
            Toast.makeText(this, "Thông tin xác nhận chuyển tiền không hợp lệ.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        FirebaseUser user = auth.getCurrentUser();
        if (user == null || user.getUid().equals(recipientUid)) {
            Toast.makeText(this, "Tài khoản người nhận không hợp lệ.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        setText(R.id.text_confirmation_amount, formatNumber(amount));
        setText(R.id.text_confirmation_type, "Chuyển tiền nội bộ demo");
        setText(R.id.text_confirmation_source_name, "Tài khoản Checking");
        setText(R.id.text_confirmation_source_number, maskAccount(sourceNumber)
                + " • Khả dụng: " + formatVnd(availableBalance));
        setText(R.id.text_confirmation_recipient_name, recipientName);
        setText(R.id.text_confirmation_recipient_account, "TDT Bank • STK " + maskAccount(recipientNumber));
        setText(R.id.text_confirmation_description, description == null || description.trim().isEmpty()
                ? "Chuyển tiền nội bộ TDT Bank" : description.trim());
        setText(R.id.text_confirmation_fee, "0 đ");
        setText(R.id.text_confirmation_auth_method, "OTP demo trong ứng dụng (60 giây)");
        setText(R.id.text_confirmation_security_notice,
                "Mã OTP được tạo trong ứng dụng để mô phỏng luồng đồ án; không phải xác thực giao dịch thật.");

        View changeAuth = findViewById(R.id.btn_change_auth);
        if (changeAuth != null) changeAuth.setVisibility(View.GONE);

        MaterialButton confirm = findViewById(R.id.btn_confirm);
        if (confirm != null) confirm.setOnClickListener(v -> {
            confirm.setEnabled(false);
            Intent intent = new Intent(this, CashTransactionOtpActivity.class);
            intent.putExtra(CashTransactionOtpActivity.EXTRA_ACCOUNT_ID, sourceId);
            intent.putExtra(CashTransactionOtpActivity.EXTRA_ACCOUNT_NUMBER, sourceNumber);
            intent.putExtra(CashTransactionOtpActivity.EXTRA_TYPE, "TRANSFER");
            intent.putExtra(CashTransactionOtpActivity.EXTRA_AMOUNT, amount);
            intent.putExtra(CashTransactionOtpActivity.EXTRA_RECIPIENT_UID, recipientUid);
            intent.putExtra(CashTransactionOtpActivity.EXTRA_RECIPIENT_ACCOUNT_ID, recipientId);
            intent.putExtra(CashTransactionOtpActivity.EXTRA_RECIPIENT_ACCOUNT_NUMBER, recipientNumber);
            intent.putExtra(CashTransactionOtpActivity.EXTRA_RECIPIENT_NAME, recipientName);
            intent.putExtra(CashTransactionOtpActivity.EXTRA_DESCRIPTION, description);
            intent.putExtra(CashTransactionOtpActivity.EXTRA_TRANSFER_ID,
                    UUID.randomUUID().toString().replace("-", ""));
            startActivity(intent);
        });
    }

    private void setText(int id, String value) {
        TextView view = findViewById(id);
        if (view != null) view.setText(value);
    }

    private String formatNumber(long value) {
        return NumberFormat.getNumberInstance(new Locale("vi", "VN")).format(value);
    }

    private String formatVnd(long value) {
        return formatNumber(value) + " đ";
    }

    private String maskAccount(String raw) {
        if (raw == null) return "••••";
        String digits = raw.replaceAll("\\D", "");
        return digits.length() <= 4 ? digits : "•••• " + digits.substring(digits.length() - 4);
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
