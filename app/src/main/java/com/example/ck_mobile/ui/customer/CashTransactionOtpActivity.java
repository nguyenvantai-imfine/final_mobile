package com.example.ck_mobile.ui.customer;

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
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.google.firebase.FirebaseException;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.PhoneAuthCredential;
import com.google.firebase.auth.PhoneAuthOptions;
import com.google.firebase.auth.PhoneAuthProvider;
import com.google.firebase.functions.FirebaseFunctions;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

public class CashTransactionOtpActivity extends BaseSecureActivity {
    public static final String EXTRA_ACCOUNT_ID = "otp_account_id";
    public static final String EXTRA_ACCOUNT_NUMBER = "otp_account_number";
    public static final String EXTRA_TYPE = "otp_transaction_type";
    public static final String EXTRA_AMOUNT = "otp_amount";
    public static final String EXTRA_PHONE = "otp_phone";
    public static final String EXTRA_CHALLENGE_ID = "otp_challenge_id";
    public static final String EXTRA_NEEDS_PHONE_LINK = "otp_needs_phone_link";

    private String accountId;
    private String accountNumber;
    private String type;
    private String phoneNumber;
    private String challengeId;
    private long amount;
    private boolean needsPhoneLink;
    private String verificationId;
    private PhoneAuthProvider.ForceResendingToken resendToken;
    private final String idempotencyKey = UUID.randomUUID().toString();
    private final StringBuilder enteredCode = new StringBuilder();
    private final List<TextView> digitSlots = new ArrayList<>();
    private Button confirmButton;
    private Button resendButton;
    private TextView timerText;
    private CountDownTimer countDownTimer;
    private boolean processingCredential;
    private int linkAttempts;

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
        phoneNumber = getIntent().getStringExtra(EXTRA_PHONE);
        challengeId = getIntent().getStringExtra(EXTRA_CHALLENGE_ID);
        amount = getIntent().getLongExtra(EXTRA_AMOUNT, 0);
        needsPhoneLink = getIntent().getBooleanExtra(EXTRA_NEEDS_PHONE_LINK, false);

        if (accountId == null || phoneNumber == null || amount <= 0 ||
                (!"DEPOSIT".equals(type) && !"WITHDRAW".equals(type))) {
            Toast.makeText(this, "Thông tin xác thực giao dịch không đầy đủ.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        bindOtpControls();
        startPhoneVerification(null);
    }

    private void bindOtpControls() {
        timerText = findViewById(R.id.text_otp_timer);
        confirmButton = findViewById(R.id.button_otp_confirm);
        resendButton = findViewById(R.id.button_otp_resend);
        if (resendButton != null) {
            resendButton.setVisibility(View.GONE);
            resendButton.setOnClickListener(v -> resendCode());
        }
        if (confirmButton != null) {
            confirmButton.setEnabled(false);
            confirmButton.setOnClickListener(v -> submitEnteredCode());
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

    private void startPhoneVerification(@Nullable PhoneAuthProvider.ForceResendingToken token) {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            finish();
            return;
        }
        processingCredential = false;
        verificationId = null;
        enteredCode.setLength(0);
        updateDigitSlots();
        if (confirmButton != null) confirmButton.setEnabled(false);
        if (resendButton != null) resendButton.setVisibility(View.GONE);
        if (timerText != null) {
            timerText.setText(needsPhoneLink
                    ? "Xác thực số điện thoại trước khi giao dịch"
                    : "Mã OTP có hiệu lực trong 60 giây");
        }

        PhoneAuthOptions.Builder builder = PhoneAuthOptions.newBuilder(auth)
                .setPhoneNumber(phoneNumber)
                .setTimeout(60L, TimeUnit.SECONDS)
                .setActivity(this)
                .setCallbacks(new PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
                    @Override
                    public void onVerificationCompleted(PhoneAuthCredential credential) {
                        processCredential(credential);
                    }

                    @Override
                    public void onVerificationFailed(FirebaseException error) {
                        processingCredential = false;
                        if (timerText != null) timerText.setText("Không gửi được OTP. Vui lòng thử lại.");
                        Toast.makeText(CashTransactionOtpActivity.this,
                                error.getMessage() == null ? "Không thể gửi OTP." : error.getMessage(),
                                Toast.LENGTH_LONG).show();
                    }

                    @Override
                    public void onCodeSent(String id, PhoneAuthProvider.ForceResendingToken tokenValue) {
                        verificationId = id;
                        resendToken = tokenValue;
                        if (confirmButton != null) confirmButton.setEnabled(true);
                        startCountdown();
                    }

                    @Override
                    public void onCodeAutoRetrievalTimeOut(String id) {
                        verificationId = id;
                    }
                });
        if (token != null) builder.setForceResendingToken(token);
        PhoneAuthProvider.verifyPhoneNumber(builder.build());
    }

    private void startCountdown() {
        if (countDownTimer != null) countDownTimer.cancel();
        countDownTimer = new CountDownTimer(60_000L, 1_000L) {
            @Override
            public void onTick(long millisUntilFinished) {
                if (timerText != null) {
                    long seconds = Math.max(0, millisUntilFinished / 1000);
                    timerText.setText(String.format(java.util.Locale.ROOT,
                            "Mã OTP còn hiệu lực %02d:%02d", seconds / 60, seconds % 60));
                }
            }

            @Override
            public void onFinish() {
                if (timerText != null) timerText.setText("Mã OTP đã hết hạn. Hãy tạo yêu cầu mới.");
                if (confirmButton != null) confirmButton.setEnabled(false);
                if (resendButton != null) resendButton.setVisibility(View.VISIBLE);
            }
        }.start();
    }

    private void resendCode() {
        if (needsPhoneLink) {
            startPhoneVerification(resendToken);
            return;
        }
        Map<String, Object> payload = new HashMap<>();
        payload.put("accountId", accountId);
        payload.put("type", type);
        payload.put("amount", amount);
        FirebaseFunctions.getInstance("asia-southeast1")
                .getHttpsCallable("createCashTransactionChallenge")
                .call(payload)
                .addOnSuccessListener(result -> {
                    Object data = result.getData();
                    if (!(data instanceof Map)) {
                        Toast.makeText(this, "Không thể tạo lại yêu cầu OTP.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    Map<?, ?> response = (Map<?, ?>) data;
                    String newPhone = response.get("phoneNumber") == null ? "" : String.valueOf(response.get("phoneNumber"));
                    if (!phoneNumber.equals(newPhone)) {
                        Toast.makeText(this, "Số điện thoại xác thực đã thay đổi. Hãy đăng nhập lại.", Toast.LENGTH_LONG).show();
                        finish();
                        return;
                    }
                    challengeId = response.get("challengeId") == null ? null : String.valueOf(response.get("challengeId"));
                    startPhoneVerification(resendToken);
                })
                .addOnFailureListener(error ->
                        Toast.makeText(this, "Không thể tạo lại OTP: " + error.getMessage(), Toast.LENGTH_LONG).show());
    }

    private void appendDigit(String digit) {
        if (processingCredential || enteredCode.length() >= 6) return;
        enteredCode.append(digit);
        updateDigitSlots();
        if (enteredCode.length() == 6 && confirmButton != null) confirmButton.setEnabled(true);
    }

    private void removeDigit() {
        if (processingCredential || enteredCode.length() == 0) return;
        enteredCode.deleteCharAt(enteredCode.length() - 1);
        updateDigitSlots();
    }

    private void updateDigitSlots() {
        for (int i = 0; i < digitSlots.size(); i++) {
            digitSlots.get(i).setText(i < enteredCode.length()
                    ? String.valueOf(enteredCode.charAt(i)) : "");
        }
    }

    private void submitEnteredCode() {
        if (verificationId == null || enteredCode.length() != 6 || processingCredential) {
            Toast.makeText(this, "Vui lòng nhập đủ 6 chữ số OTP.", Toast.LENGTH_SHORT).show();
            return;
        }
        PhoneAuthCredential credential = PhoneAuthProvider.getCredential(
                verificationId, enteredCode.toString());
        processCredential(credential);
    }

    private void processCredential(PhoneAuthCredential credential) {
        if (processingCredential) return;
        processingCredential = true;
        if (confirmButton != null) confirmButton.setEnabled(false);
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            finish();
            return;
        }

        if (needsPhoneLink) {
            user.linkWithCredential(credential)
                    .addOnSuccessListener(result -> {
                        needsPhoneLink = false;
                        challengeId = null;
                        createChallengeAfterPhoneLink();
                    })
                    .addOnFailureListener(error -> {
                        processingCredential = false;
                        linkAttempts++;
                        if (linkAttempts >= 3) {
                            Toast.makeText(this, "Đã vượt quá 3 lần xác thực. Vui lòng thử lại sau.", Toast.LENGTH_LONG).show();
                            finish();
                        } else {
                            enteredCode.setLength(0);
                            updateDigitSlots();
                            if (confirmButton != null) confirmButton.setEnabled(verificationId != null);
                            Toast.makeText(this, "Không thể liên kết số điện thoại: " + error.getMessage(), Toast.LENGTH_LONG).show();
                        }
                    });
            return;
        }

        user.reauthenticate(credential)
                .addOnSuccessListener(result -> executeCashTransaction(user))
                .addOnFailureListener(error -> {
                    processingCredential = false;
                    if (error instanceof FirebaseAuthInvalidCredentialsException) {
                        registerInvalidOtpAttempt();
                    } else {
                        if (confirmButton != null) confirmButton.setEnabled(true);
                        Toast.makeText(this, "Không thể xác thực lại: " + error.getMessage(), Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void createChallengeAfterPhoneLink() {
        Map<String, Object> payload = new HashMap<>();
        payload.put("accountId", accountId);
        payload.put("type", type);
        payload.put("amount", amount);
        FirebaseFunctions.getInstance("asia-southeast1")
                .getHttpsCallable("createCashTransactionChallenge")
                .call(payload)
                .addOnSuccessListener(result -> {
                    Object data = result.getData();
                    if (!(data instanceof Map)) {
                        processingCredential = false;
                        Toast.makeText(this, "Không tạo được yêu cầu giao dịch.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    Map<?, ?> response = (Map<?, ?>) data;
                    challengeId = response.get("challengeId") == null ? null : String.valueOf(response.get("challengeId"));
                    String returnedPhone = response.get("phoneNumber") == null ? "" : String.valueOf(response.get("phoneNumber"));
                    if (challengeId == null || !phoneNumber.equals(returnedPhone)) {
                        processingCredential = false;
                        Toast.makeText(this, "Số điện thoại không khớp hồ sơ khách hàng.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    Toast.makeText(this, "Đã liên kết số điện thoại. Hệ thống gửi OTP xác nhận giao dịch.", Toast.LENGTH_LONG).show();
                    startPhoneVerification(null);
                })
                .addOnFailureListener(error -> {
                    processingCredential = false;
                    Toast.makeText(this, error.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    private void registerInvalidOtpAttempt() {
        if (challengeId == null) {
            Toast.makeText(this, "Mã OTP liên kết số điện thoại không đúng.", Toast.LENGTH_SHORT).show();
            return;
        }
        Map<String, Object> payload = new HashMap<>();
        payload.put("challengeId", challengeId);
        FirebaseFunctions.getInstance("asia-southeast1")
                .getHttpsCallable("registerCashOtpFailure")
                .call(payload)
                .addOnSuccessListener(result -> {
                    processingCredential = false;
                    enteredCode.setLength(0);
                    updateDigitSlots();
                    Object data = result.getData();
                    int attemptsLeft = 0;
                    boolean locked = false;
                    if (data instanceof Map) {
                        Map<?, ?> response = (Map<?, ?>) data;
                        Object left = response.get("attemptsLeft");
                        if (left instanceof Number) attemptsLeft = ((Number) left).intValue();
                        locked = Boolean.TRUE.equals(response.get("locked"));
                    }
                    if (locked) {
                        Toast.makeText(this, "OTP bị khóa sau 3 lần nhập sai.", Toast.LENGTH_LONG).show();
                        finish();
                    } else {
                        if (timerText != null) timerText.setText("OTP không đúng. Còn " + attemptsLeft + " lần thử.");
                        if (confirmButton != null) confirmButton.setEnabled(true);
                    }
                })
                .addOnFailureListener(error -> {
                    processingCredential = false;
                    if (confirmButton != null) confirmButton.setEnabled(true);
                    Toast.makeText(this, "Không ghi nhận được lần nhập OTP sai. " + error.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    private void executeCashTransaction(FirebaseUser user) {
        if (challengeId == null) {
            processingCredential = false;
            Toast.makeText(this, "Không tìm thấy yêu cầu giao dịch.", Toast.LENGTH_LONG).show();
            return;
        }
        user.getIdToken(true)
                .addOnSuccessListener(token -> {
                    Map<String, Object> payload = new HashMap<>();
                    payload.put("challengeId", challengeId);
                    payload.put("idempotencyKey", idempotencyKey);
                    FirebaseFunctions.getInstance("asia-southeast1")
                            .getHttpsCallable("executeCashTransaction")
                            .call(payload)
                            .addOnSuccessListener(result -> handleTransactionResult(result.getData()))
                            .addOnFailureListener(error -> {
                                processingCredential = false;
                                if (confirmButton != null) confirmButton.setEnabled(true);
                                Toast.makeText(this, "Giao dịch chưa được ghi nhận: " + error.getMessage(), Toast.LENGTH_LONG).show();
                            });
                })
                .addOnFailureListener(error -> {
                    processingCredential = false;
                    if (confirmButton != null) confirmButton.setEnabled(true);
                    Toast.makeText(this, "Không làm mới được phiên xác thực. Vui lòng thử lại.", Toast.LENGTH_LONG).show();
                });
    }

    private void handleTransactionResult(Object data) {
        if (!(data instanceof Map)) {
            processingCredential = false;
            Toast.makeText(this, "Phản hồi giao dịch không hợp lệ.", Toast.LENGTH_LONG).show();
            return;
        }
        Map<?, ?> result = (Map<?, ?>) data;
        Intent intent = new Intent(this, CashTransactionReceiptActivity.class);
        intent.putExtra(CashTransactionReceiptActivity.EXTRA_TRANSACTION_ID, stringValue(result.get("transactionId")));
        intent.putExtra(CashTransactionReceiptActivity.EXTRA_TYPE, stringValue(result.get("type")));
        intent.putExtra(CashTransactionReceiptActivity.EXTRA_AMOUNT, numberValue(result.get("amount")));
        intent.putExtra(CashTransactionReceiptActivity.EXTRA_BALANCE_BEFORE, numberValue(result.get("balanceBefore")));
        intent.putExtra(CashTransactionReceiptActivity.EXTRA_BALANCE_AFTER, numberValue(result.get("balanceAfter")));
        intent.putExtra(CashTransactionReceiptActivity.EXTRA_ACCOUNT_ID, stringValue(result.get("accountId")));
        intent.putExtra(CashTransactionReceiptActivity.EXTRA_ACCOUNT_NUMBER, stringValue(result.get("accountNumber")));
        startActivity(intent);
        finish();
    }

    private String stringValue(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private long numberValue(Object value) {
        return value instanceof Number ? ((Number) value).longValue() : 0L;
    }

    @Override
    protected void onDestroy() {
        if (countDownTimer != null) countDownTimer.cancel();
        super.onDestroy();
    }
}
