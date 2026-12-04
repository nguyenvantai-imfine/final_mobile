package com.example.ck_mobile.ui.customer;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.example.ck_mobile.R;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.firestore.DocumentSnapshot;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Demo payment-provider selection. A successful simulated provider response
 * continues to the shared transaction authorization flow; the account is not
 * credited until OTP (below the configured threshold) or face verification
 * (at/above the configured threshold) completes successfully.
 */
public class PaymentGatewayActivity extends BaseSecureActivity {
    private static final String CONFIG_DOCUMENT = "payment_providers";

    private String accountId;
    private String accountNumber;
    private long amount;

    private TextView amountView;
    private TextView accountView;
    private TextView statusView;
    private RadioGroup providerGroup;
    private MaterialButton continueButton;

    private final List<ProviderOption> providerOptions = new ArrayList<>();
    private ProviderOption selectedProvider;

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_CUSTOMER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_payment_gateway);

        accountId = getIntent().getStringExtra(CashTransactionOtpActivity.EXTRA_ACCOUNT_ID);
        accountNumber = getIntent().getStringExtra(CashTransactionOtpActivity.EXTRA_ACCOUNT_NUMBER);
        amount = getIntent().getLongExtra(CashTransactionOtpActivity.EXTRA_AMOUNT, 0L);

        if (isBlank(accountId) || isBlank(accountNumber) || amount <= 0L) {
            Toast.makeText(this, "Thông tin nạp tiền không hợp lệ.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        amountView = findViewById(R.id.tv_payment_amount);
        accountView = findViewById(R.id.tv_payment_account);
        statusView = findViewById(R.id.tv_gateway_status);
        providerGroup = findViewById(R.id.radio_payment_providers);
        continueButton = findViewById(R.id.btn_continue_payment);

        amountView.setText(formatVnd(amount));
        accountView.setText("Tài khoản Checking • " + maskAccount(accountNumber) + " • Demo");
        continueButton.setOnClickListener(v -> handlePaymentAttempt());
        providerGroup.setOnCheckedChangeListener((group, checkedId) -> {
            View checked = group.findViewById(checkedId);
            if (checked != null && checked.getTag() instanceof ProviderOption) {
                selectedProvider = (ProviderOption) checked.getTag();
                updateContinueState();
            }
        });

        loadProviderConfiguration();
    }

    private void loadProviderConfiguration() {
        continueButton.setEnabled(false);
        statusView.setText("Đang tải danh mục nhà cung cấp demo từ Firestore...");
        db.collection("config").document(CONFIG_DOCUMENT).get()
                .addOnSuccessListener(this, this::onProviderConfigurationLoaded)
                .addOnFailureListener(this, error -> {
                    if (isFinishing() || isDestroyed()) return;
                    statusView.setText("Không tải được cấu hình nhà cung cấp demo.");
                    Toast.makeText(this,
                            "Không đọc được config/payment_providers. Kiểm tra Firestore Rules và dữ liệu seed.",
                            Toast.LENGTH_LONG).show();
                });
    }

    private void onProviderConfigurationLoaded(DocumentSnapshot document) {
        if (isFinishing() || isDestroyed()) return;
        if (document == null || !document.exists()
                || !Boolean.TRUE.equals(document.getBoolean("active"))
                || !Boolean.TRUE.equals(document.getBoolean("isDemo"))) {
            showMissingConfiguration();
            return;
        }

        Object rawProviders = document.get("providers");
        if (!(rawProviders instanceof List<?>)) {
            showMissingConfiguration();
            return;
        }

        providerOptions.clear();
        for (Object rawProvider : (List<?>) rawProviders) {
            if (!(rawProvider instanceof Map<?, ?>)) continue;
            @SuppressWarnings("unchecked")
            Map<String, Object> values = (Map<String, Object>) rawProvider;
            ProviderOption option = parseProvider(values);
            if (option != null) providerOptions.add(option);
        }
        Collections.sort(providerOptions, Comparator.comparingInt(option -> option.displayOrder));

        if (providerOptions.isEmpty()) {
            showMissingConfiguration();
            return;
        }

        providerGroup.removeAllViews();
        for (ProviderOption provider : providerOptions) {
            RadioButton button = createRadioButton(
                    provider.providerName + "\n" + provider.description
                            + "\nPhí mô phỏng: " + formatVnd(provider.feeVnd),
                    provider);
            providerGroup.addView(button, radioLayoutParams());
        }

        statusView.setText("Chọn một nhà cung cấp. Thanh toán demo sẽ tự động hoàn tất sau khi bạn xác thực giao dịch.");
        RadioButton firstProvider = (RadioButton) providerGroup.getChildAt(0);
        if (firstProvider != null) providerGroup.check(firstProvider.getId());
    }

    private ProviderOption parseProvider(Map<String, Object> values) {
        if (!Boolean.TRUE.equals(values.get("active"))
                || !Boolean.TRUE.equals(values.get("isDemo"))) return null;

        String code = readString(values.get("providerCode"));
        String name = readString(values.get("providerName"));
        String description = readString(values.get("description"));
        long fee = readWholeNumber(values.get("feeVnd"), -1L);
        long minimum = readWholeNumber(values.get("minAmount"), -1L);
        long maximum = readWholeNumber(values.get("maxAmount"), -1L);
        int order = (int) readWholeNumber(values.get("displayOrder"), 100L);

        if (isBlank(code) || isBlank(name) || isBlank(description)
                || fee < 0L || minimum <= 0L || maximum < minimum) return null;

        return new ProviderOption(code, name, description, fee, minimum, maximum, order);
    }

    private void showMissingConfiguration() {
        providerOptions.clear();
        providerGroup.removeAllViews();
        selectedProvider = null;
        statusView.setText("Chưa có cấu hình nhà cung cấp demo hoặc cấu hình không hợp lệ.");
        continueButton.setEnabled(false);
        Toast.makeText(this,
                "Thiếu config/payment_providers. Chạy node seed-payment-providers.js --apply.",
                Toast.LENGTH_LONG).show();
    }

    private RadioButton createRadioButton(String text, ProviderOption tag) {
        RadioButton button = new RadioButton(this);
        button.setId(View.generateViewId());
        button.setText(text);
        button.setTextSize(14f);
        button.setPadding(dp(8), dp(12), dp(8), dp(12));
        button.setTag(tag);
        return button;
    }

    private RadioGroup.LayoutParams radioLayoutParams() {
        RadioGroup.LayoutParams params = new RadioGroup.LayoutParams(
                RadioGroup.LayoutParams.MATCH_PARENT,
                RadioGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(6);
        return params;
    }

    private void updateContinueState() {
        boolean amountInRange = selectedProvider != null
                && amount >= selectedProvider.minAmount
                && amount <= selectedProvider.maxAmount;
        continueButton.setEnabled(amountInRange);
        if (selectedProvider == null) {
            statusView.setText("Vui lòng chọn nhà cung cấp thanh toán mô phỏng.");
        } else if (!amountInRange) {
            statusView.setText("Số tiền phải nằm trong khoảng "
                    + formatVnd(selectedProvider.minAmount) + " – "
                    + formatVnd(selectedProvider.maxAmount) + ".");
        } else {
            statusView.setText("Đã chọn " + selectedProvider.providerName
                    + ". Sau khi xác thực, số tiền sẽ được cộng vào tài khoản demo.");
        }
    }

    /**
     * Choosing a provider simulates a successful payment response immediately.
     * The shared OTP Activity enforces OTP below 10,000,000 VND and face
     * authorization at/above 10,000,000 VND before writing the demo ledger.
     */
    private void handlePaymentAttempt() {
        if (selectedProvider == null) {
            Toast.makeText(this, "Hãy chọn nhà cung cấp thanh toán.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (amount < selectedProvider.minAmount || amount > selectedProvider.maxAmount) {
            Toast.makeText(this, "Số tiền không nằm trong giới hạn của kênh nạp.", Toast.LENGTH_LONG).show();
            return;
        }

        continueButton.setEnabled(false);
        openDemoOtp();
    }

    private void openDemoOtp() {
        Intent intent = new Intent(this, CashTransactionOtpActivity.class);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_ACCOUNT_ID, accountId);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_ACCOUNT_NUMBER, accountNumber);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_TYPE, "DEPOSIT");
        intent.putExtra(CashTransactionOtpActivity.EXTRA_AMOUNT, amount);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_DESCRIPTION,
                "Nạp tiền mô phỏng qua " + selectedProvider.providerName);
        startActivity(intent);
        finish();
    }

    private String readString(Object value) {
        return value instanceof String ? ((String) value).trim() : "";
    }

    private long readWholeNumber(Object value, long fallback) {
        if (!(value instanceof Number)) return fallback;
        double raw = ((Number) value).doubleValue();
        long whole = ((Number) value).longValue();
        return Double.isFinite(raw) && raw == (double) whole ? whole : fallback;
    }

    private String formatVnd(long value) {
        return NumberFormat.getNumberInstance(new Locale("vi", "VN")).format(value) + " đ";
    }

    private String maskAccount(String raw) {
        if (raw == null) return "••••";
        String digits = raw.replaceAll("\\s+", "");
        return digits.length() <= 4 ? digits : "•••• " + digits.substring(digits.length() - 4);
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static class ProviderOption {
        final String providerCode;
        final String providerName;
        final String description;
        final long feeVnd;
        final long minAmount;
        final long maxAmount;
        final int displayOrder;

        ProviderOption(String providerCode, String providerName, String description,
                       long feeVnd, long minAmount, long maxAmount, int displayOrder) {
            this.providerCode = providerCode;
            this.providerName = providerName;
            this.description = description;
            this.feeVnd = feeVnd;
            this.minAmount = minAmount;
            this.maxAmount = maxAmount;
            this.displayOrder = displayOrder;
        }
    }
}
