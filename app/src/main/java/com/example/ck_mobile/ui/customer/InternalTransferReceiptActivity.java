package com.example.ck_mobile.ui.customer;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.example.ck_mobile.R;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;

import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class InternalTransferReceiptActivity extends BaseSecureActivity {
    public static final String EXTRA_TRANSFER_ID = "t26_receipt_transfer_id";
    public static final String EXTRA_AMOUNT = "t26_receipt_amount";
    public static final String EXTRA_SOURCE_NUMBER = "t26_receipt_source_number";
    public static final String EXTRA_RECIPIENT_NUMBER = "t26_receipt_recipient_number";
    public static final String EXTRA_RECIPIENT_NAME = "t26_receipt_recipient_name";
    public static final String EXTRA_DESCRIPTION = "t26_receipt_description";

    private String transferId;

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_CUSTOMER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_transaction_result_success);

        transferId = getIntent().getStringExtra(EXTRA_TRANSFER_ID);
        long amount = getIntent().getLongExtra(EXTRA_AMOUNT, 0L);
        String sourceNumber = getIntent().getStringExtra(EXTRA_SOURCE_NUMBER);
        String recipientNumber = getIntent().getStringExtra(EXTRA_RECIPIENT_NUMBER);
        String recipientName = getIntent().getStringExtra(EXTRA_RECIPIENT_NAME);
        String description = getIntent().getStringExtra(EXTRA_DESCRIPTION);

        if (transferId == null || transferId.trim().isEmpty() || amount <= 0) {
            Toast.makeText(this, "Không có dữ liệu biên lai hợp lệ.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        setText(R.id.text_transfer_result_amount, "−" + NumberFormat.getNumberInstance(new Locale("vi", "VN")).format(amount));
        setText(R.id.text_transfer_result_reference, transferId);
        setText(R.id.text_transfer_result_time,
                new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", new Locale("vi", "VN")).format(new Date()));
        setText(R.id.text_transfer_result_recipient_name,
                recipientName == null ? "Khách hàng TDT Bank" : recipientName);
        setText(R.id.text_transfer_result_recipient_account,
                "TDT Bank • STK " + maskAccount(recipientNumber));
        setText(R.id.text_transfer_result_sender_account,
                "Checking • " + maskAccount(sourceNumber));
        setText(R.id.text_transfer_result_memo,
                description == null || description.trim().isEmpty()
                        ? "Chuyển tiền nội bộ TDT Bank" : description.trim());
        setText(R.id.text_transfer_result_fee, "Miễn phí (0 đ)");
        setText(R.id.text_transfer_result_demo_notice,
                "Giao dịch mô phỏng trên tài khoản demo. OTP được tạo trong ứng dụng; không dùng cho tiền thật.");

        View copy = findViewById(R.id.btn_copy_ref);
        if (copy != null) copy.setOnClickListener(v -> {
            ClipboardManager manager = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (manager != null) {
                manager.setPrimaryClip(ClipData.newPlainText("Mã giao dịch", transferId));
                Toast.makeText(this, "Đã sao chép mã giao dịch.", Toast.LENGTH_SHORT).show();
            }
        });

        View back = findViewById(R.id.btn_back);
        if (back != null) back.setOnClickListener(v -> openHome());
        View home = findViewById(R.id.btn_go_home);
        if (home != null) home.setOnClickListener(v -> openHome());
        View again = findViewById(R.id.btn_new_transfer);
        if (again != null) again.setOnClickListener(v -> {
            startActivity(new Intent(this, InternalTransferActivity.class));
            finish();
        });
        View more = findViewById(R.id.btn_more);
        if (more != null) more.setVisibility(View.GONE);
        View share = findViewById(R.id.btn_share_receipt);
        if (share != null) share.setVisibility(View.GONE);
        View save = findViewById(R.id.btn_save_receipt);
        if (save != null) save.setVisibility(View.GONE);
    }

    private void openHome() {
        Intent intent = new Intent(this, CustomerMainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(intent);
        finish();
    }

    private void setText(int id, String value) {
        TextView view = findViewById(id);
        if (view != null) view.setText(value);
    }

    private String formatVnd(long value) {
        return NumberFormat.getNumberInstance(new Locale("vi", "VN")).format(value) + " đ";
    }

    private String maskAccount(String raw) {
        if (raw == null) return "••••";
        String digits = raw.replaceAll("\\D", "");
        return digits.length() <= 4 ? digits : "•••• " + digits.substring(digits.length() - 4);
    }
}
