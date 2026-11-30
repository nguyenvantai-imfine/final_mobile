package com.example.ck_mobile.ui.customer;

import android.content.Intent;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.view.View;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.example.ck_mobile.R;
import com.example.ck_mobile.repository.CashTransactionRepository;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.google.firebase.auth.FirebaseUser;

import java.text.NumberFormat;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class CashTransactionOtpActivity extends BaseSecureActivity {
    public static final String EXTRA_ACCOUNT_ID = "otp_account_id";
    public static final String EXTRA_ACCOUNT_NUMBER = "otp_account_number";
    public static final String EXTRA_TYPE = "otp_transaction_type";
    public static final String EXTRA_AMOUNT = "otp_amount";

    private static final long OTP_VALIDITY_MS = 60_000L;
    private static final int MAX_OTP_ATTEMPTS = 3;
    private static final SecureRandom RANDOM = new SecureRandom();

    private String accountId;
    private String accountNumber;
    private String type;
    private long amount;
    private String generatedOtp;
    private long expiresAtMs;
    private int failedAttempts;
    private boolean otpExpired;
    private boolean processing;

    private final StringBuilder enteredCode = new StringBuilder();
    private final List<TextView> digitSlots = new ArrayList<>();

    private Button confirmButton;
    private Button resendButton;
    private TextView timerText;
    private TextView notificationText;
    private TextView transactionTargetText;
    private TextView transactionAmountText;
    private CountDownTimer countDownTimer;

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_CUSTOMER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_otp_2fa);

        accountId = getIntent().getStringExtra(EXTRA_ACCOUNT_ID);
        accountNumber = getIntent().getStringExtra(EXTRA_ACCOUNT_NUMBER);
        type = getIntent().getStringExtra(EXTRA_TYPE);
        amount = getIntent().getLongExtra(EXTRA_AMOUNT, 0L);

        if (accountId == null || accountId.trim().isEmpty() || amount <= 0 ||
                (!"DEPOSIT".equals(type) && !"WITHDRAW".equals(type))) {
            Toast.makeText(this, "Thông tin giao dịch không hợp lệ.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        bindOtpControls();
        bindTransactionSummary();
        generateDemoOtp();
    }

    private void bindOtpControls() {
        timerText = findViewById(R.id.text_otp_timer);
        notificationText = findViewById(R.id.text_otp_demo_notice);
        confirmButton = findViewById(R.id.button_otp_confirm);
        resendButton = findViewById(R.id.button_otp_resend);

        if (confirmButton != null) {
            confirmButton.setEnabled(false);
            confirmButton.setOnClickListener(v -> submitEnteredCode());
        }
        if (resendButton != null) {
            resendButton.setVisibility(View.GONE);
            resendButton.setOnClickListener(v -> generateDemoOtp());
        }

        LinearLayout slots = findViewById(R.id.otp_digits);
        if (slots != null) {
            for (int i = 0; i < slots.getChildCount(); i++) {
                View child = slots.getChildAt(i);
                if (child instanceof TextView) digitSlots.add((TextView) child);
            }
        }

        GridLayout keypad = findViewById(R.id.keypad_otp);
        if (keypad != null) {
            for (int i = 0; i < keypad.getChildCount(); i++) {
                View child = keypad.getChildAt(i);
                if (child instanceof Button) {
                    Button key = (Button) child;
                    String digit = key.getText() == null ? "" : key.getText().toString().trim();
                    if (digit.matches("\\d")) {
                        key.setOnClickListener(v -> appendDigit(digit));
                    }
                }
            }
        }

        ImageButton backspace = findViewById(R.id.button_otp_backspace);
        if (backspace != null) backspace.setOnClickListener(v -> removeDigit());
        ImageButton back = findViewById(R.id.button_otp_back);
        if (back != null) back.setOnClickListener(v -> finish());
    }

    private void bindTransactionSummary() {
        transactionTargetText = findViewById(R.id.text_otp_transaction_target);
        transactionAmountText = findViewById(R.id.text_otp_transaction_amount);

        if (transactionTargetText != null) {
            transactionTargetText.setText("Tài khoản Checking • " + maskAccount(accountNumber));
        }
        if (transactionAmountText != null) {
            String prefix = "DEPOSIT".equals(type) ? "+" : "−";
            transactionAmountText.setText(prefix + formatVnd(amount));
        }
    }

    /**
     * Demo notification only: the code is displayed inside this screen and is not
     * delivered by SMS or treated as production-grade OTP authentication.
     */
    private void generateDemoOtp() {
        generatedOtp = String.format(Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000));
        failedAttempts = 0;
        otpExpired = false;
        enteredCode.setLength(0);
        updateDigitSlots();

        expiresAtMs = System.currentTimeMillis() + OTP_VALIDITY_MS;
        if (notificationText != null) {
            notificationText.setText("THÔNG BÁO TDT BANK\n"
                    + "Mã OTP demo của bạn: " + generatedOtp
                    + "\nMã có hiệu lực trong 60 giây. Đây là mã mô phỏng hiển thị trong ứng dụng.");
        }
        if (timerText != null) timerText.setText("Mã OTP còn hiệu lực 01:00");
        if (confirmButton != null) confirmButton.setEnabled(false);
        if (resendButton != null) resendButton.setVisibility(View.GONE);
        startCountdown();
    }

    private void startCountdown() {
        if (countDownTimer != null) countDownTimer.cancel();
        countDownTimer = new CountDownTimer(OTP_VALIDITY_MS, 1_000L) {
            @Override
            public void onTick(long millisUntilFinished) {
                if (timerText != null) {
                    long seconds = Math.max(0L, millisUntilFinished / 1000L);
                    timerText.setText(String.format(Locale.ROOT,
                            "Mã OTP còn hiệu lực %02d:%02d", seconds / 60L, seconds % 60L));
                }
            }

            @Override
            public void onFinish() {
                expireOtp("Mã OTP đã hết hạn. Vui lòng tạo mã mới.");
            }
        }.start();
    }

    private void expireOtp(String message) {
        otpExpired = true;
        if (countDownTimer != null) countDownTimer.cancel();
        if (timerText != null) timerText.setText(message);
        if (confirmButton != null) confirmButton.setEnabled(false);
        if (resendButton != null) resendButton.setVisibility(View.VISIBLE);
    }

    private void appendDigit(String digit) {
        if (processing || otpExpired || enteredCode.length() >= 6) return;
        enteredCode.append(digit);
        updateDigitSlots();
        if (enteredCode.length() == 6 && confirmButton != null) {
            confirmButton.setEnabled(true);
        }
    }

    private void removeDigit() {
        if (processing || otpExpired || enteredCode.length() == 0) return;
        enteredCode.deleteCharAt(enteredCode.length() - 1);
        updateDigitSlots();
        if (confirmButton != null) confirmButton.setEnabled(false);
    }

    private void updateDigitSlots() {
        for (int i = 0; i < digitSlots.size(); i++) {
            digitSlots.get(i).setText(i < enteredCode.length()
                    ? String.valueOf(enteredCode.charAt(i)) : "");
        }
    }

    private void submitEnteredCode() {
        if (processing) return;
        if (otpExpired || System.currentTimeMillis() >= expiresAtMs) {
            expireOtp("Mã OTP đã hết hạn. Vui lòng tạo mã mới.");
            return;
        }
        if (enteredCode.length() != 6) {
            Toast.makeText(this, "Vui lòng nhập đủ 6 chữ số OTP.", Toast.LENGTH_SHORT).show();
            return;
        }

        if (!generatedOtp.equals(enteredCode.toString())) {
            failedAttempts++;
            enteredCode.setLength(0);
            updateDigitSlots();
            if (confirmButton != null) confirmButton.setEnabled(false);

            int attemptsLeft = MAX_OTP_ATTEMPTS - failedAttempts;
            if (attemptsLeft <= 0) {
                expireOtp("Bạn đã nhập sai OTP 3 lần. Hãy tạo mã mới.");
            } else if (timerText != null) {
                timerText.setText("OTP chưa đúng. Bạn còn " + attemptsLeft + " lần thử.");
            }
            Toast.makeText(this, "Mã OTP không chính xác.", Toast.LENGTH_SHORT).show();
            return;
        }

        executeDemoTransaction();
    }

    private void executeDemoTransaction() {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            Toast.makeText(this, "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        processing = true;
        if (confirmButton != null) confirmButton.setEnabled(false);
        if (resendButton != null) resendButton.setEnabled(false);

        new CashTransactionRepository().executeDemoCashTransaction(
                user.getUid(), accountId, type, amount,
                new CashTransactionRepository.Callback() {
                    @Override
                    public void onSuccess(CashTransactionRepository.Result result) {
                        if (isFinishing() || isDestroyed()) return;
                        Intent intent = new Intent(CashTransactionOtpActivity.this,
                                CashTransactionReceiptActivity.class);
                        intent.putExtra(CashTransactionReceiptActivity.EXTRA_TRANSACTION_ID,
                                result.getTransactionId());
                        intent.putExtra(CashTransactionReceiptActivity.EXTRA_TYPE, result.getType());
                        intent.putExtra(CashTransactionReceiptActivity.EXTRA_AMOUNT, result.getAmount());
                        intent.putExtra(CashTransactionReceiptActivity.EXTRA_BALANCE_BEFORE,
                                result.getBalanceBefore());
                        intent.putExtra(CashTransactionReceiptActivity.EXTRA_BALANCE_AFTER,
                                result.getBalanceAfter());
                        intent.putExtra(CashTransactionReceiptActivity.EXTRA_ACCOUNT_ID, accountId);
                        intent.putExtra(CashTransactionReceiptActivity.EXTRA_ACCOUNT_NUMBER,
                                result.getAccountNumber());
                        startActivity(intent);
                        finish();
                    }

                    @Override
                    public void onError(String message) {
                        if (isFinishing() || isDestroyed()) return;
                        processing = false;
                        if (confirmButton != null) {
                            confirmButton.setEnabled(enteredCode.length() == 6 && !otpExpired);
                        }
                        if (resendButton != null) resendButton.setEnabled(true);
                        Toast.makeText(CashTransactionOtpActivity.this,
                                message, Toast.LENGTH_LONG).show();
                    }
                });
    }

    private String formatVnd(long value) {
        return NumberFormat.getNumberInstance(new Locale("vi", "VN")).format(value) + " đ";
    }

    private String maskAccount(String raw) {
        if (raw == null || raw.trim().isEmpty()) return "••••";
        String digits = raw.replaceAll("\\s+", "");
        return digits.length() <= 4 ? digits : "•••• " + digits.substring(digits.length() - 4);
    }

    @Override
    protected void onDestroy() {
        if (countDownTimer != null) countDownTimer.cancel();
        super.onDestroy();
    }
}
