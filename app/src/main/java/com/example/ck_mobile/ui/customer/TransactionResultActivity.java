package com.example.ck_mobile.ui.customer;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.example.ck_mobile.R;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;

import java.text.NumberFormat;
import java.util.Locale;

/**
 * T32: Màn hình kết quả/biên lai giao dịch chung
 * - Dùng cho mọi loại giao dịch: cash, internal transfer, interbank transfer, utilities
 * - Hỗ trợ cả trạng thái SUCCESS và FAILED
 * - Hiển thị thông tin giao dịch, biên lai, các hành động (chia sẻ, lưu PDF, về trang chủ)
 */
public class TransactionResultActivity extends BaseSecureActivity {

    public static final String EXTRA_STATUS = "tx_result_status"; // SUCCESS or FAILED
    public static final String EXTRA_TYPE = "tx_result_type"; // DEPOSIT, WITHDRAW, TRANSFER, INTERBANK, UTILITY
    public static final String EXTRA_AMOUNT = "tx_result_amount";
    public static final String EXTRA_FEE = "tx_result_fee";
    public static final String EXTRA_REFERENCE = "tx_result_reference";
    public static final String EXTRA_TIME = "tx_result_time";
    public static final String EXTRA_SENDER_ACCOUNT = "tx_result_sender_account";
    public static final String EXTRA_RECIPIENT_NAME = "tx_result_recipient_name";
    public static final String EXTRA_RECIPIENT_ACCOUNT = "tx_result_recipient_account";
    public static final String EXTRA_DESCRIPTION = "tx_result_description";
    public static final String EXTRA_ERROR_MESSAGE = "tx_result_error_message";
    public static final String EXTRA_BALANCE_AFTER = "tx_result_balance_after";

    private String status;
    private String type;
    private long amount;
    private long fee;
    private long balanceAfter;

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_CUSTOMER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        status = getIntent().getStringExtra(EXTRA_STATUS);
        type = getIntent().getStringExtra(EXTRA_TYPE);
        amount = getIntent().getLongExtra(EXTRA_AMOUNT, 0);
        fee = getIntent().getLongExtra(EXTRA_FEE, 0);
        balanceAfter = getIntent().getLongExtra(EXTRA_BALANCE_AFTER, 0);

        String reference = getIntent().getStringExtra(EXTRA_REFERENCE);
        String time = getIntent().getStringExtra(EXTRA_TIME);
        String senderAccount = getIntent().getStringExtra(EXTRA_SENDER_ACCOUNT);
        String recipientName = getIntent().getStringExtra(EXTRA_RECIPIENT_NAME);
        String recipientAccount = getIntent().getStringExtra(EXTRA_RECIPIENT_ACCOUNT);
        String description = getIntent().getStringExtra(EXTRA_DESCRIPTION);
        String errorMessage = getIntent().getStringExtra(EXTRA_ERROR_MESSAGE);

        boolean isSuccess = "SUCCESS".equals(status);

        setContentView(isSuccess ? R.layout.activity_transaction_result_success : R.layout.activity_transaction_result_failure);

        if (isSuccess) {
            setupSuccessView(reference, time, senderAccount, recipientName, recipientAccount, description);
        } else {
            setupFailureView(errorMessage, reference);
        }
    }

    private void setupSuccessView(String reference, String time, String senderAccount,
                                   String recipientName, String recipientAccount, String description) {
        // Amount
        TextView amountView = findViewById(R.id.text_transfer_result_amount);
        if (amountView != null) {
            amountView.setText(formatVnd(amount));
        }

        // Reference
        TextView refView = findViewById(R.id.text_transfer_result_reference);
        if (refView != null) {
            refView.setText(reference != null ? reference : "—");
        }

        // Time
        TextView timeView = findViewById(R.id.text_transfer_result_time);
        if (timeView != null) {
            timeView.setText(time != null ? time : "Vừa xong");
        }

        // Recipient info (for transfers)
        TextView recipientNameView = findViewById(R.id.text_transfer_result_recipient_name);
        TextView recipientAccountView = findViewById(R.id.text_transfer_result_recipient_account);
        if (recipientNameView != null && recipientName != null) {
            recipientNameView.setText(recipientName);
        }
        if (recipientAccountView != null && recipientAccount != null) {
            recipientAccountView.setText(recipientAccount);
        }

        // Sender account
        TextView senderView = findViewById(R.id.text_transfer_result_sender_account);
        if (senderView != null && senderAccount != null) {
            senderView.setText(maskAccount(senderAccount));
        }

        // Description/Memo
        TextView memoView = findViewById(R.id.text_transfer_result_memo);
        if (memoView != null) {
            memoView.setText(description != null && !description.isEmpty() ? description : "Không có nội dung");
        }

        // Fee
        TextView feeView = findViewById(R.id.text_transfer_result_fee);
        if (feeView != null) {
            feeView.setText(fee > 0 ? formatVnd(fee) : "Miễn phí");
        }

        // Demo notice
        TextView demoNotice = findViewById(R.id.text_transfer_result_demo_notice);
        if (demoNotice != null) {
            demoNotice.setText("Giao dịch mô phỏng trên tài khoản demo. Chưa thực hiện thanh toán thực tế.");
        }

        // Actions
        LinearLayout btnHome = findViewById(R.id.btn_go_home);
        LinearLayout btnNewTransfer = findViewById(R.id.btn_new_transfer);
        LinearLayout btnShare = findViewById(R.id.btn_share_receipt);
        LinearLayout btnSave = findViewById(R.id.btn_save_receipt);

        if (btnHome != null) {
            btnHome.setOnClickListener(v -> goHome());
        }
        if (btnNewTransfer != null) {
            btnNewTransfer.setOnClickListener(v -> newTransaction());
        }
        if (btnShare != null) {
            btnShare.setOnClickListener(v -> shareReceipt());
        }
        if (btnSave != null) {
            btnSave.setOnClickListener(v -> saveReceipt());
        }

        // Back button
        ImageView btnBack = findViewById(R.id.btn_back);
        if (btnBack != null) {
            btnBack.setOnClickListener(v -> finish());
        }
    }

    private void setupFailureView(String errorMessage, String reference) {
        TextView errorView = findViewById(R.id.text_error_message);
        TextView refView = findViewById(R.id.text_error_reference);

        if (errorView != null) {
            errorView.setText(errorMessage != null ? errorMessage : "Giao dịch thất bại. Vui lòng thử lại.");
        }
        if (refView != null) {
            refView.setText(reference != null ? "Mã tham chiếu: " + reference : "");
        }

        // Retry and Home buttons
        Button btnRetry = findViewById(R.id.btn_retry);
        Button btnHome = findViewById(R.id.btn_home);

        if (btnRetry != null) {
            btnRetry.setOnClickListener(v -> {
                finish(); // Go back to previous screen to retry
            });
        }
        if (btnHome != null) {
            btnHome.setOnClickListener(v -> goHome());
        }

        // Back button
        ImageView btnBack = findViewById(R.id.btn_back);
        if (btnBack != null) {
            btnBack.setOnClickListener(v -> finish());
        }
    }

    private void goHome() {
        Intent intent = new Intent(this, CustomerMainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(intent);
        finish();
    }

    private void newTransaction() {
        // Navigate based on transaction type
        Intent intent;
        if ("DEPOSIT".equals(type) || "WITHDRAW".equals(type)) {
            intent = new Intent(this, CashTransactionActivity.class);
        } else if ("TRANSFER".equals(type)) {
            intent = new Intent(this, InternalTransferActivity.class);
        } else if ("INTERBANK".equals(type)) {
            intent = new Intent(this, InterbankTransferActivity.class);
        } else {
            intent = new Intent(this, CustomerMainActivity.class);
        }
        startActivity(intent);
        finish();
    }

    private void shareReceipt() {
        // Demo: show toast
        android.widget.Toast.makeText(this, "Chia sẻ biên lai (demo)", android.widget.Toast.LENGTH_SHORT).show();
    }

    private void saveReceipt() {
        // Demo: show toast
        android.widget.Toast.makeText(this, "Lưu biên lai PDF (demo)", android.widget.Toast.LENGTH_SHORT).show();
    }

    private String formatVnd(long value) {
        return NumberFormat.getNumberInstance(new Locale("vi", "VN")).format(value) + " đ";
    }

    private String maskAccount(String raw) {
        if (raw == null || raw.trim().isEmpty()) return "Tài khoản";
        String digits = raw.replaceAll("\\s+", "");
        if (digits.length() <= 4) return raw;
        return "•••• " + digits.substring(digits.length() - 4);
    }
}
