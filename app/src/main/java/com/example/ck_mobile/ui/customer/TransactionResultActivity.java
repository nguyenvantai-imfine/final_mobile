package com.example.ck_mobile.ui.customer;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;

import com.example.ck_mobile.R;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;

import java.io.OutputStream;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class TransactionResultActivity extends BaseSecureActivity {

    public static final String EXTRA_STATUS = "tx_result_status";
    public static final String EXTRA_TYPE = "tx_result_type";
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
    private String reference;
    private String time;
    private String senderAccount;
    private String recipientName;
    private String recipientAccount;
    private String description;
    private String errorMessage;

    private final ActivityResultLauncher<String> createPdfLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument("application/pdf"),
                    this::writeReceiptPdf);

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_CUSTOMER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Intent source = getIntent();
        status = source.getStringExtra(EXTRA_STATUS);
        type = source.getStringExtra(EXTRA_TYPE);
        amount = source.getLongExtra(EXTRA_AMOUNT, 0L);
        fee = source.getLongExtra(EXTRA_FEE, 0L);
        balanceAfter = source.getLongExtra(EXTRA_BALANCE_AFTER, 0L);
        reference = source.getStringExtra(EXTRA_REFERENCE);
        time = source.getStringExtra(EXTRA_TIME);
        senderAccount = source.getStringExtra(EXTRA_SENDER_ACCOUNT);
        recipientName = source.getStringExtra(EXTRA_RECIPIENT_NAME);
        recipientAccount = source.getStringExtra(EXTRA_RECIPIENT_ACCOUNT);
        description = source.getStringExtra(EXTRA_DESCRIPTION);
        errorMessage = source.getStringExtra(EXTRA_ERROR_MESSAGE);

        boolean success = "SUCCESS".equalsIgnoreCase(status);
        setContentView(success
                ? R.layout.activity_transaction_result_success
                : R.layout.activity_transaction_result_failure);

        if (success) {
            setupSuccessView();
        } else {
            setupFailureView();
        }
    }

    private void setupSuccessView() {
        TextView statusView = findViewById(R.id.text_transaction_result_status);
        if (statusView != null) {
            statusView.setText("INTERBANK".equalsIgnoreCase(type)
                    || "INTERBANK_TRANSFER".equalsIgnoreCase(type)
                    ? "Mô phỏng chuyển liên ngân hàng hoàn tất"
                    : "TOPUP".equalsIgnoreCase(type)
                    ? "Đã ghi nhận khoản thanh toán"
                    : "FLIGHT".equalsIgnoreCase(type)
                    ? "Đã ghi nhận yêu cầu đặt vé máy bay"
                    : "HOTEL".equalsIgnoreCase(type)
                    ? "Đã ghi nhận yêu cầu đặt phòng"
                    : "MOVIE".equalsIgnoreCase(type)
                    ? "Đã ghi nhận yêu cầu đặt vé xem phim"
                    : "SHOP".equalsIgnoreCase(type)
                    ? "Đã ghi nhận đơn mua sắm"
                    : "Giao dịch demo thành công!");
        }

        setText(R.id.text_transfer_result_amount, formatVnd(amount));
        setText(R.id.text_transfer_result_reference, valueOrFallback(reference, "—"));
        setText(R.id.text_transfer_result_time, valueOrFallback(time, "Không có thời gian"));
        setText(R.id.text_transfer_result_recipient_name, valueOrFallback(recipientName, "—"));
        setText(R.id.text_transfer_result_recipient_account, valueOrFallback(maskAccountIfAccount(recipientAccount), "—"));
        setText(R.id.text_transfer_result_sender_account, maskAccount(senderAccount));
        setText(R.id.text_transfer_result_memo,
                description == null || description.trim().isEmpty() ? "Không có nội dung" : description.trim());
        setText(R.id.text_transfer_result_fee, fee > 0L ? formatVnd(fee) : "Miễn phí");

        TextView demoNotice = findViewById(R.id.text_transfer_result_demo_notice);
        if (demoNotice != null) {
            if ("TOPUP".equalsIgnoreCase(type)) {
                demoNotice.setText("TDT Bank đã ghi nhận khoản thanh toán, cập nhật số dư Checking và lưu lịch sử giao dịch. Ứng dụng hiện chưa kết nối trực tiếp với nhà mạng nên chưa xác nhận thuê bao đã nhận tiền.");
            } else if ("FLIGHT".equalsIgnoreCase(type)) {
                demoNotice.setText("TDT Bank đã ghi nhận đơn vé máy bay demo, trừ số dư Checking và lưu lịch sử. Chưa có vé điện tử hoặc xác nhận chỗ từ hãng bay thật.");
            } else if ("HOTEL".equalsIgnoreCase(type)) {
                demoNotice.setText("TDT Bank đã ghi nhận khoản đặt phòng mô phỏng, trừ số dư Checking và lưu đơn hàng. Chưa có đặt chỗ hoặc xác nhận phòng từ khách sạn thật.");
            } else if ("MOVIE".equalsIgnoreCase(type)) {
                demoNotice.setText("TDT Bank đã ghi nhận khoản đặt vé mô phỏng, trừ số dư Checking và lưu đơn hàng. Ghế và suất chiếu chưa được đặt chỗ hoặc xác nhận bởi rạp thật.");
            } else if ("SHOP".equalsIgnoreCase(type)) {
                demoNotice.setText("TDT Bank đã ghi nhận đơn hàng từ giỏ, trừ số dư Checking và lưu từng mặt hàng. Ứng dụng chưa gửi đơn hoặc thanh toán tới cửa hàng thật.");
            } else if ("INTERBANK".equalsIgnoreCase(type) || "INTERBANK_TRANSFER".equalsIgnoreCase(type)) {
                String balanceNotice = balanceAfter > 0L
                        ? " Số dư khả dụng của tài khoản demo sau giao dịch: " + formatVnd(balanceAfter) + "."
                        : "";
                demoNotice.setText("Giao dịch mô phỏng nội bộ TDT Bank: số dư tài khoản demo đã được cập nhật và lịch sử đã lưu. Ứng dụng không gửi lệnh tới Napas/ngân hàng nhận."
                        + balanceNotice);
            } else if ("BILL".equalsIgnoreCase(type) || "UTILITY".equalsIgnoreCase(type)) {
                demoNotice.setText("Thanh toán tiện ích demo đã được ghi nhận. Tài khoản Checking đã bị trừ tiền, đơn hàng/hóa đơn và lịch sử giao dịch đã được lưu trên Firestore. Số dư khả dụng sau thanh toán: "
                        + formatVnd(balanceAfter) + ". Không có kết nối hoặc thanh toán tới nhà cung cấp thật.");
            } else {
                demoNotice.setText("Giao dịch demo TDT Bank. Dữ liệu hiển thị từ kết quả xử lý trong ứng dụng; không đại diện cho thanh toán tiền thật.");
            }
        }

        View back = findViewById(R.id.btn_back);
        if (back != null) back.setOnClickListener(v -> finish());

        View copy = findViewById(R.id.btn_copy_ref);
        if (copy != null) copy.setOnClickListener(v -> copyReference());

        View share = findViewById(R.id.btn_share_receipt);
        if (share != null) share.setOnClickListener(v -> shareReceipt());

        View save = findViewById(R.id.btn_save_receipt);
        if (save != null) save.setOnClickListener(v -> saveReceipt());

        View home = findViewById(R.id.btn_go_home);
        if (home != null) home.setOnClickListener(v -> goHome());

        View newTransaction = findViewById(R.id.btn_new_transfer);
        if (newTransaction != null) newTransaction.setOnClickListener(v -> newTransaction());
    }

    private void setupFailureView() {
        setText(R.id.text_error_amount, formatVnd(amount));
        setText(R.id.text_error_message,
                errorMessage == null || errorMessage.trim().isEmpty()
                        ? "Giao dịch chưa được hoàn tất. Vui lòng kiểm tra thông tin và thử lại."
                        : errorMessage.trim());
        setText(R.id.text_error_status, "Không thành công");
        setText(R.id.text_error_reference,
                reference == null || reference.trim().isEmpty()
                        ? "Chưa có mã tham chiếu" : "Mã tham chiếu: " + reference);
        setText(R.id.text_error_type, transactionTypeLabel(type));
        setText(R.id.text_error_source_name, "Tài khoản nguồn");
        setText(R.id.text_error_source_number, maskAccount(senderAccount));
        setText(R.id.text_error_recipient, recipientDisplay());
        setText(R.id.text_error_time, valueOrFallback(time, "Không xác định"));

        View retry = findViewById(R.id.btn_retry);
        if (retry != null) retry.setOnClickListener(v -> newTransaction());

        View home = findViewById(R.id.btn_go_home);
        if (home != null) home.setOnClickListener(v -> goHome());

        View back = findViewById(R.id.btn_back);
        if (back != null) back.setOnClickListener(v -> finish());
    }

    private void setText(int viewId, String value) {
        TextView view = findViewById(viewId);
        if (view != null) view.setText(value == null ? "" : value);
    }

    private String recipientDisplay() {
        if (recipientName != null && !recipientName.trim().isEmpty()
                && recipientAccount != null && !recipientAccount.trim().isEmpty()) {
            return recipientName + " • " + maskAccountIfAccount(recipientAccount);
        }
        if (recipientName != null && !recipientName.trim().isEmpty()) return recipientName;
        if (recipientAccount != null && !recipientAccount.trim().isEmpty()) {
            return maskAccountIfAccount(recipientAccount);
        }
        return "Chưa xác định";
    }

    private String transactionTypeLabel(String rawType) {
        if (rawType == null) return "Giao dịch";
        switch (rawType.toUpperCase(Locale.ROOT)) {
            case "DEPOSIT": return "Nạp tiền demo";
            case "WITHDRAW": return "Rút tiền demo";
            case "TRANSFER": return "Chuyển khoản nội bộ";
            case "INTERBANK":
            case "INTERBANK_TRANSFER": return "Chuyển liên ngân hàng (mô phỏng)";
            case "BILL": return "Thanh toán hóa đơn tiện ích";
            case "TOPUP": return "Nạp tiền điện thoại";
            case "FLIGHT": return "Đặt vé máy bay (mô phỏng)";
            case "HOTEL": return "Đặt phòng khách sạn (mô phỏng)";
            case "MOVIE": return "Đặt vé xem phim (mô phỏng)";
            case "SHOP": return "Mua sắm từ giỏ hàng";
            case "UTILITY": return "Thanh toán tiện ích";
            default: return rawType;
        }
    }

    private void goHome() {
        Intent intent = new Intent(this, CustomerMainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(intent);
        finish();
    }

    private void newTransaction() {
        Intent intent;
        if ("DEPOSIT".equalsIgnoreCase(type) || "WITHDRAW".equalsIgnoreCase(type)) {
            intent = new Intent(this, CashTransactionActivity.class);
            intent.putExtra(CashTransactionActivity.EXTRA_TYPE, type);
        } else if ("TRANSFER".equalsIgnoreCase(type)) {
            intent = new Intent(this, InternalTransferActivity.class);
        } else if ("INTERBANK".equalsIgnoreCase(type)
                || "INTERBANK_TRANSFER".equalsIgnoreCase(type)) {
            intent = new Intent(this, InterbankTransferActivity.class);
        } else if ("BILL".equalsIgnoreCase(type) || "UTILITY".equalsIgnoreCase(type)
                || "TOPUP".equalsIgnoreCase(type) || "FLIGHT".equalsIgnoreCase(type)
                || "HOTEL".equalsIgnoreCase(type) || "MOVIE".equalsIgnoreCase(type)
                || "SHOP".equalsIgnoreCase(type)) {
            intent = new Intent(this, CustomerUtilitiesActivity.class);
        } else {
            intent = new Intent(this, CustomerMainActivity.class);
        }
        startActivity(intent);
        finish();
    }

    private void copyReference() {
        if (reference == null || reference.trim().isEmpty()) {
            Toast.makeText(this, "Không có mã tham chiếu để sao chép.", Toast.LENGTH_SHORT).show();
            return;
        }
        ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (clipboard == null) {
            Toast.makeText(this, "Không thể sao chép mã tham chiếu.", Toast.LENGTH_SHORT).show();
            return;
        }
        clipboard.setPrimaryClip(ClipData.newPlainText("Mã tham chiếu", reference));
        Toast.makeText(this, "Đã sao chép mã tham chiếu.", Toast.LENGTH_SHORT).show();
    }

    private void shareReceipt() {
        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType("text/plain");
        shareIntent.putExtra(Intent.EXTRA_SUBJECT, "Biên lai giao dịch TDT Bank");
        shareIntent.putExtra(Intent.EXTRA_TEXT, buildReceiptText());
        startActivity(Intent.createChooser(shareIntent, "Chia sẻ biên lai"));
    }

    private void saveReceipt() {
        String safeReference = reference == null || reference.trim().isEmpty()
                ? "giao-dich" : reference.replaceAll("[^A-Za-z0-9_-]", "_");
        createPdfLauncher.launch("TDT-Bank-" + safeReference + ".pdf");
    }

    private void writeReceiptPdf(Uri destination) {
        if (destination == null) return;

        PdfDocument document = new PdfDocument();
        OutputStream output = null;
        try {
            PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(595, 842, 1).create();
            PdfDocument.Page page = document.startPage(pageInfo);
            Canvas canvas = page.getCanvas();

            Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            titlePaint.setTextSize(22f);
            titlePaint.setFakeBoldText(true);

            Paint bodyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            bodyPaint.setTextSize(13f);

            int y = 64;
            canvas.drawText("TDT BANK", 44, y, titlePaint);
            y += 32;
            canvas.drawText("BIÊN LAI GIAO DỊCH", 44, y, bodyPaint);
            y += 32;

            for (String line : buildReceiptLines()) {
                for (String wrapped : wrapLine(line, 72)) {
                    canvas.drawText(wrapped, 44, y, bodyPaint);
                    y += 22;
                }
                if (y > 780) break;
            }

            document.finishPage(page);
            output = getContentResolver().openOutputStream(destination);
            if (output == null) throw new IllegalStateException("Không mở được tệp đích.");
            document.writeTo(output);
            Toast.makeText(this, "Đã lưu biên lai PDF.", Toast.LENGTH_LONG).show();
        } catch (Exception error) {
            Toast.makeText(this, "Không thể lưu PDF: " + valueOrFallback(error.getLocalizedMessage(), "Lỗi ghi tệp."),
                    Toast.LENGTH_LONG).show();
        } finally {
            try {
                if (output != null) output.close();
            } catch (Exception ignored) {
            }
            document.close();
        }
    }

    private String buildReceiptText() {
        StringBuilder builder = new StringBuilder();
        for (String line : buildReceiptLines()) {
            if (builder.length() > 0) builder.append('\n');
            builder.append(line);
        }
        return builder.toString();
    }

    private List<String> buildReceiptLines() {
        List<String> lines = new ArrayList<>();
        lines.add("Trạng thái: " + ("SUCCESS".equalsIgnoreCase(status) ? "Thành công" : "Thất bại"));
        lines.add("Loại giao dịch: " + transactionTypeLabel(type));
        lines.add("Số tiền: " + formatVnd(amount));
        lines.add("Phí: " + (fee > 0L ? formatVnd(fee) : "Miễn phí"));
        if ("SUCCESS".equalsIgnoreCase(status)
                && ("INTERBANK".equalsIgnoreCase(type) || "INTERBANK_TRANSFER".equalsIgnoreCase(type)
                    || "BILL".equalsIgnoreCase(type) || "UTILITY".equalsIgnoreCase(type)
                    || "TOPUP".equalsIgnoreCase(type) || "FLIGHT".equalsIgnoreCase(type)
                    || "HOTEL".equalsIgnoreCase(type) || "MOVIE".equalsIgnoreCase(type)
                    || "SHOP".equalsIgnoreCase(type))) {
            lines.add("Số dư khả dụng sau giao dịch: " + formatVnd(balanceAfter));
        }
        lines.add("Mã tham chiếu: " + valueOrFallback(reference, "—"));
        lines.add("Thời gian: " + valueOrFallback(time, "—"));
        lines.add("Tài khoản nguồn: " + maskAccount(senderAccount));
        lines.add("Người nhận/ngân hàng: " + valueOrFallback(recipientName, "—"));
        lines.add("Tài khoản nhận: " + valueOrFallback(maskAccountIfAccount(recipientAccount), "—"));
        lines.add("Nội dung: " + valueOrFallback(description, "Không có nội dung"));
        if (errorMessage != null && !errorMessage.trim().isEmpty()) {
            lines.add("Lý do: " + errorMessage.trim());
        }
        if ("TOPUP".equalsIgnoreCase(type)) {
            lines.add("Lưu ý: TDT Bank đã ghi nhận khoản thanh toán nội bộ; ứng dụng chưa gửi yêu cầu nạp tiền tới nhà mạng.");
        } else if ("FLIGHT".equalsIgnoreCase(type)) {
            lines.add("Lưu ý: Đơn vé chỉ được ghi nhận trong TDT Bank demo, chưa có vé điện tử hoặc xác nhận từ hãng bay thật.");
        } else if ("HOTEL".equalsIgnoreCase(type)) {
            lines.add("Lưu ý: Đơn đặt phòng chỉ được ghi nhận trong TDT Bank demo, chưa có xác nhận từ khách sạn thật.");
        } else if ("MOVIE".equalsIgnoreCase(type)) {
            lines.add("Lưu ý: Vé và ghế chỉ được ghi nhận trong TDT Bank demo, chưa có xác nhận từ rạp chiếu thật.");
        } else if ("SHOP".equalsIgnoreCase(type)) {
            lines.add("Lưu ý: Đơn hàng demo đã được ghi nhận trong TDT Bank; chưa gửi đơn hoặc thanh toán tới cửa hàng thật.");
        } else if ("INTERBANK".equalsIgnoreCase(type) || "INTERBANK_TRANSFER".equalsIgnoreCase(type)) {
            lines.add("Lưu ý: Giao dịch mô phỏng; không gửi lệnh thanh toán tới ngân hàng và không trừ số dư.");
        } else {
            lines.add("Lưu ý: Giao dịch demo TDT Bank.");
        }
        return lines;
    }

    private List<String> wrapLine(String line, int maxChars) {
        List<String> result = new ArrayList<>();
        String remaining = line == null ? "" : line;
        while (remaining.length() > maxChars) {
            int split = remaining.lastIndexOf(' ', maxChars);
            if (split <= 0) split = maxChars;
            result.add(remaining.substring(0, split));
            remaining = remaining.substring(split).trim();
        }
        result.add(remaining);
        return result;
    }

    private String formatVnd(long value) {
        return NumberFormat.getNumberInstance(new Locale("vi", "VN")).format(value) + " đ";
    }

    private String maskAccountIfAccount(String raw) {
        if (raw == null || raw.trim().isEmpty()) return "—";
        String digits = raw.replaceAll("\\D", "");
        if (digits.length() < 6) return raw;
        return maskAccount(digits);
    }

    private String maskAccount(String raw) {
        if (raw == null || raw.trim().isEmpty()) return "—";
        String digits = raw.replaceAll("\\D", "");
        if (digits.length() < 6) return raw;
        return "•••• " + digits.substring(digits.length() - 4);
    }

    private String valueOrFallback(String value, String fallback) {
        return value == null || value.trim().isEmpty() ? fallback : value.trim();
    }
}
