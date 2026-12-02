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

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.ActivityResult;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;

import com.example.ck_mobile.R;
import com.example.ck_mobile.repository.CashTransactionRepository;
import com.example.ck_mobile.repository.InternalTransferRepository;
import com.example.ck_mobile.repository.InterbankTransferRepository;
import com.example.ck_mobile.repository.UtilityBillRepository;
import com.example.ck_mobile.repository.UtilityCheckoutRepository;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.example.ck_mobile.utils.ShopCartStore;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.UUID;

public class CashTransactionOtpActivity extends BaseSecureActivity {
    public static final String EXTRA_ACCOUNT_ID = "otp_account_id";
    public static final String EXTRA_ACCOUNT_NUMBER = "otp_account_number";
    public static final String EXTRA_TYPE = "otp_transaction_type";
    public static final String EXTRA_AMOUNT = "otp_amount";
    public static final String EXTRA_RECIPIENT_UID = "otp_recipient_uid";
    public static final String EXTRA_RECIPIENT_ACCOUNT_ID = "otp_recipient_account_id";
    public static final String EXTRA_RECIPIENT_ACCOUNT_NUMBER = "otp_recipient_account_number";
    public static final String EXTRA_RECIPIENT_NAME = "otp_recipient_name";
    public static final String EXTRA_DESCRIPTION = "otp_description";
    public static final String EXTRA_TRANSFER_ID = "otp_transfer_id";
    public static final String EXTRA_FEE = "otp_interbank_fee";
    public static final String EXTRA_BANK_CODE = "otp_interbank_bank_code";
    public static final String EXTRA_BANK_NAME = "otp_interbank_bank_name";
    public static final String EXTRA_INTERBANK_RECIPIENT_ACCOUNT = "otp_interbank_recipient_account";
    public static final String EXTRA_BILL_ORDER_ID = "otp_bill_order_id";
    public static final String EXTRA_TOPUP_ITEM_ID = "otp_topup_item_id";
    public static final String EXTRA_TOPUP_PROVIDER_NAME = "otp_topup_provider_name";
    public static final String EXTRA_TOPUP_PHONE_NUMBER = "otp_topup_phone_number";
    public static final String EXTRA_UTILITY_ITEM_ID = "otp_utility_item_id";
    public static final String EXTRA_UTILITY_PROVIDER_NAME = "otp_utility_provider_name";
    public static final String EXTRA_UTILITY_DETAILS = "otp_utility_details";

    private static final long OTP_VALIDITY_MS = 60_000L;
    private static final int MAX_OTP_ATTEMPTS = 3;
    private static final long DEFAULT_HIGH_VALUE_THRESHOLD_VND = 10_000_000L;
    private static final SecureRandom RANDOM = new SecureRandom();

    private String accountId;
    private String accountNumber;
    private String type;
    private long amount;
    private String recipientUid;
    private String recipientAccountId;
    private String recipientAccountNumber;
    private String recipientNameMasked;
    private String description;
    private String transferId;
    private String interbankBankCode;
    private String interbankBankName;
    private String interbankRecipientAccount;
    private String billOrderId;
    private String topUpItemId;
    private String topUpProviderName;
    private String topUpPhoneNumber;
    private String utilityItemId;
    private String utilityProviderName;
    private HashMap<String, Object> utilityDetails;
    private long interbankFee;
    private String generatedOtp;
    private long expiresAtMs;
    private int failedAttempts;
    private boolean otpExpired;
    private boolean processing;
    private boolean securityCheckComplete;
    private boolean faceVerified;
    private long highValueThresholdVnd = DEFAULT_HIGH_VALUE_THRESHOLD_VND;

    private final ActivityResultLauncher<Intent> faceAuthorizationLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), this::onFaceAuthorizationResult);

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
        recipientUid = getIntent().getStringExtra(EXTRA_RECIPIENT_UID);
        recipientAccountId = getIntent().getStringExtra(EXTRA_RECIPIENT_ACCOUNT_ID);
        recipientAccountNumber = getIntent().getStringExtra(EXTRA_RECIPIENT_ACCOUNT_NUMBER);
        recipientNameMasked = getIntent().getStringExtra(EXTRA_RECIPIENT_NAME);
        description = getIntent().getStringExtra(EXTRA_DESCRIPTION);
        transferId = getIntent().getStringExtra(EXTRA_TRANSFER_ID);
        interbankBankCode = getIntent().getStringExtra(EXTRA_BANK_CODE);
        interbankBankName = getIntent().getStringExtra(EXTRA_BANK_NAME);
        interbankRecipientAccount = getIntent().getStringExtra(EXTRA_INTERBANK_RECIPIENT_ACCOUNT);
        billOrderId = getIntent().getStringExtra(EXTRA_BILL_ORDER_ID);
        topUpItemId = getIntent().getStringExtra(EXTRA_TOPUP_ITEM_ID);
        topUpProviderName = getIntent().getStringExtra(EXTRA_TOPUP_PROVIDER_NAME);
        topUpPhoneNumber = getIntent().getStringExtra(EXTRA_TOPUP_PHONE_NUMBER);
        utilityItemId = getIntent().getStringExtra(EXTRA_UTILITY_ITEM_ID);
        utilityProviderName = getIntent().getStringExtra(EXTRA_UTILITY_PROVIDER_NAME);
        Object rawUtilityDetails = getIntent().getSerializableExtra(EXTRA_UTILITY_DETAILS);
        if (rawUtilityDetails instanceof HashMap) {
            utilityDetails = (HashMap<String, Object>) rawUtilityDetails;
        }
        interbankFee = getIntent().getLongExtra(EXTRA_FEE, 0L);

        boolean cashType = "DEPOSIT".equals(type) || "WITHDRAW".equals(type);
        boolean transferType = "TRANSFER".equals(type)
                && recipientUid != null && recipientAccountId != null
                && recipientAccountNumber != null && transferId != null;
        boolean interbankType = "INTERBANK_TRANSFER".equals(type)
                && !isBlank(transferId) && transferId.matches("[A-Za-z0-9_-]{16,80}")
                && !isBlank(interbankBankCode) && !isBlank(interbankBankName)
                && isValidInterbankAccount(interbankRecipientAccount) && interbankFee >= 0L;
        boolean billType = "BILL".equals(type) && !isBlank(billOrderId);
        boolean topUpType = "TOPUP".equals(type)
                && !isBlank(topUpItemId) && !isBlank(topUpProviderName)
                && topUpPhoneNumber != null && topUpPhoneNumber.matches("^0[0-9]{9}$");
        boolean bookingType = ("FLIGHT".equals(type) || "HOTEL".equals(type)
                || "MOVIE".equals(type) || "GIFT".equals(type) || "INSURANCE".equals(type))
                && !isBlank(utilityItemId) && !isBlank(utilityProviderName)
                && utilityDetails != null && !utilityDetails.isEmpty();
        boolean shopCartType = "SHOP".equals(type)
                && !isBlank(utilityItemId) && !isBlank(utilityProviderName)
                && utilityDetails != null && utilityDetails.get("cartItems") instanceof List
                && !((List<?>) utilityDetails.get("cartItems")).isEmpty()
                && !isBlank(utilityDetails.get("deliveryAddress") instanceof String
                    ? (String) utilityDetails.get("deliveryAddress") : null);
        if (accountId == null || accountId.trim().isEmpty()
                || amount <= 0 || (!cashType && !transferType && !interbankType && !billType
                && !topUpType && !bookingType && !shopCartType)) {
            Toast.makeText(this, "Thông tin giao dịch không hợp lệ.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        bindOtpControls();
        bindTransactionSummary();
        loadThresholdAndStartSecurityStep();
    }

    private void loadThresholdAndStartSecurityStep() {
        securityCheckComplete = false;
        setOtpKeypadEnabled(false);

        // BILL, TOPUP, FLIGHT, HOTEL, MOVIE and SHOP always use the shared demo OTP.
        // The locally generated code is a UI simulation, not production authentication.
        if ("BILL".equals(type) || "TOPUP".equals(type)
                || "FLIGHT".equals(type) || "HOTEL".equals(type)
                || "MOVIE".equals(type) || "SHOP".equals(type)
                || "GIFT".equals(type) || "INSURANCE".equals(type)) {
            securityCheckComplete = true;
            setOtpKeypadEnabled(true);
            generateDemoOtp();
            return;
        }
        if (notificationText != null) {
            notificationText.setText("Đang tải ngưỡng xác thực giao dịch từ cấu hình ngân hàng...");
        }
        if (timerText != null) timerText.setText("Đang kiểm tra yêu cầu bảo mật");

        FirebaseFirestore.getInstance().collection("config").document("limits").get()
                .addOnSuccessListener(this, (DocumentSnapshot document) -> {
                    if (isFinishing() || isDestroyed()) return;
                    Object rawThreshold = document == null || !document.exists()
                            ? null : document.get("highValueThreshold");
                    if (!(rawThreshold instanceof Number)) {
                        failSecurityConfiguration("Thiếu ngưỡng giao dịch giá trị cao trong config/limits.");
                        return;
                    }
                    double raw = ((Number) rawThreshold).doubleValue();
                    long configured = ((Number) rawThreshold).longValue();
                    if (!Double.isFinite(raw) || raw != (double) configured || configured <= 0L) {
                        failSecurityConfiguration("Ngưỡng giao dịch giá trị cao không hợp lệ.");
                        return;
                    }

                    highValueThresholdVnd = configured;
                    long securityAmount = getSecurityAmount();
                    if (securityAmount <= 0L) {
                        failSecurityConfiguration("Tổng số tiền và phí không hợp lệ.");
                        return;
                    }
                    if (securityAmount >= highValueThresholdVnd) {
                        launchFaceAuthorization();
                    } else {
                        securityCheckComplete = true;
                        setOtpKeypadEnabled(true);
                        generateDemoOtp();
                    }
                })
                .addOnFailureListener(this, error -> {
                    if (!isFinishing() && !isDestroyed()) {
                        failSecurityConfiguration(
                                "Không thể tải cấu hình bảo mật. Giao dịch đã bị dừng để an toàn.");
                    }
                });
    }

    private void launchFaceAuthorization() {
        if (isFinishing() || isDestroyed()) return;
        setOtpKeypadEnabled(false);
        if (notificationText != null) {
            notificationText.setText("Giao dịch " + formatVnd(getSecurityAmount())
                    + " đạt ngưỡng xác thực " + formatVnd(highValueThresholdVnd)
                    + ". Hãy hoàn thành kiểm tra khuôn mặt trước khi tiếp tục.");
        }
        if (timerText != null) timerText.setText("Đang chờ kiểm tra khuôn mặt");
        Intent intent = new Intent(this, CustomerEkycFaceActivity.class);
        intent.putExtra(CustomerEkycFaceActivity.EXTRA_PURPOSE,
                CustomerEkycFaceActivity.PURPOSE_TRANSACTION_AUTH);
        faceAuthorizationLauncher.launch(intent);
    }

    private void onFaceAuthorizationResult(ActivityResult result) {
        if (isFinishing() || isDestroyed()) return;
        Intent data = result == null ? null : result.getData();
        boolean passed = result != null && result.getResultCode() == RESULT_OK
                && data != null
                && data.getBooleanExtra(CustomerEkycFaceActivity.EXTRA_FACE_VERIFIED, false);
        if (!passed) {
            openTransactionResult("FAILED", "Xác thực khuôn mặt chưa hoàn tất. Giao dịch chưa được thực hiện.",
                    buildReference("CANCEL"));
            return;
        }

        faceVerified = true;
        securityCheckComplete = true;
        // High-value flow: a successful face challenge is the final demo
        // authorization step. Do not show or require the OTP screen.
        setOtpKeypadEnabled(false);
        if (countDownTimer != null) countDownTimer.cancel();
        if (notificationText != null) {
            notificationText.setText("Xác thực khuôn mặt thành công. Đang thực hiện giao dịch...");
        }
        if (timerText != null) timerText.setText("Đang xử lý giao dịch");
        executeDemoTransaction();
    }

    private void setOtpKeypadEnabled(boolean enabled) {
        GridLayout keypad = findViewById(R.id.keypad_otp);
        if (keypad != null) {
            for (int i = 0; i < keypad.getChildCount(); i++) {
                keypad.getChildAt(i).setEnabled(enabled);
            }
        }
        ImageButton backspace = findViewById(R.id.button_otp_backspace);
        if (backspace != null) backspace.setEnabled(enabled);
        if (confirmButton != null) confirmButton.setEnabled(false);
    }

    private void failSecurityConfiguration(String message) {
        securityCheckComplete = false;
        setOtpKeypadEnabled(false);
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        openTransactionResult("FAILED", message, buildReference("ERR"));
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
            if ("TRANSFER".equals(type)) {
                String name = recipientNameMasked == null ? "Người nhận TDT Bank" : recipientNameMasked;
                transactionTargetText.setText(name + " • " + maskAccount(recipientAccountNumber));
            } else if ("INTERBANK_TRANSFER".equals(type)) {
                transactionTargetText.setText(interbankBankName + " (" + interbankBankCode + ")"
                        + " • " + maskAccount(interbankRecipientAccount));
            } else if ("TOPUP".equals(type)) {
                transactionTargetText.setText(topUpProviderName + " • " + maskPhone(topUpPhoneNumber));
            } else if ("FLIGHT".equals(type)) {
                transactionTargetText.setText(stringUtilityDetail("flightCode") + " • "
                        + stringUtilityDetail("originCity") + " → "
                        + stringUtilityDetail("destinationCity"));
            } else if ("HOTEL".equals(type)) {
                transactionTargetText.setText(stringUtilityDetail("hotelName") + " • "
                        + stringUtilityDetail("roomType"));
            } else if ("MOVIE".equals(type)) {
                transactionTargetText.setText(stringUtilityDetail("cinemaName") + " • "
                        + stringUtilityDetail("movieTitle"));
            } else if ("SHOP".equals(type)) {
                Object rawLines = utilityDetails == null ? null : utilityDetails.get("cartItems");
                int count = rawLines instanceof List ? ((List<?>) rawLines).size() : 0;
                transactionTargetText.setText("Giỏ hàng • " + count + " sản phẩm");
            } else if ("BILL".equals(type)) {
                transactionTargetText.setText(description == null ? "Hóa đơn tiện ích" : description);
            } else {
                transactionTargetText.setText("Tài khoản Checking • " + maskAccount(accountNumber));
            }
        }
        if (transactionAmountText != null) {
            if ("INTERBANK_TRANSFER".equals(type)) {
                transactionAmountText.setText(formatVnd(amount) + " + phí " + formatVnd(interbankFee)
                        + " = " + formatVnd(getSecurityAmount()));
            } else {
                String prefix = "DEPOSIT".equals(type) ? "+" : "−";
                transactionAmountText.setText(prefix + formatVnd(amount));
            }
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
            String faceNotice = faceVerified
                    ? "\nKiểm tra khuôn mặt demo: Đã hoàn tất."
                    : "";
            notificationText.setText("THÔNG BÁO TDT BANK\n"
                    + "Mã OTP demo của bạn: " + generatedOtp
                    + "\nMã có hiệu lực trong 60 giây. Đây là mã mô phỏng hiển thị trong ứng dụng."
                    + faceNotice);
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
        if (!securityCheckComplete || processing || otpExpired || enteredCode.length() >= 6) return;
        enteredCode.append(digit);
        updateDigitSlots();
        if (enteredCode.length() == 6 && confirmButton != null) {
            confirmButton.setEnabled(true);
        }
    }

    private void removeDigit() {
        if (!securityCheckComplete || processing || otpExpired || enteredCode.length() == 0) return;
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
        if (!securityCheckComplete || processing) return;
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

        if ("BILL".equals(type)) {
            new UtilityBillRepository().payDemoBillAfterOtp(
                    user.getUid(), accountId, billOrderId, amount,
                    new UtilityBillRepository.PaymentCallback() {
                        @Override
                        public void onSuccess(UtilityBillRepository.PaymentResult result) {
                            if (isFinishing() || isDestroyed()) return;
                            openTransactionResult("SUCCESS", null, result.transactionId,
                                    "BILL", result.amount, 0L, result.accountNumber,
                                    result.description, null, result.description,
                                    result.availableBalanceAfter);
                        }

                        @Override
                        public void onError(String message) {
                            if (isFinishing() || isDestroyed()) return;
                            openTransactionResult("FAILED", message, buildReference("ERR-BILL"),
                                    "BILL", amount, 0L, accountNumber,
                                    description, null, description, 0L);
                        }
                    });
            return;
        }

        if ("TOPUP".equals(type)) {
            executeDemoTopUp(user);
            return;
        }

        if ("FLIGHT".equals(type) || "HOTEL".equals(type) || "MOVIE".equals(type)) {
            executeDemoCatalogUtility(user);
            return;
        }

        if ("SHOP".equals(type)) {
            executeDemoShopCart(user);
            return;
        }

        if ("INTERBANK_TRANSFER".equals(type)) {
            new InterbankTransferRepository().executeDemoInterbankTransfer(
                    user.getUid(), transferId, accountId, accountNumber,
                    interbankBankCode, interbankBankName, interbankRecipientAccount,
                    amount, interbankFee, description, faceVerified,
                    new InterbankTransferRepository.Callback() {
                        @Override
                        public void onSuccess(InterbankTransferRepository.Result result) {
                            if (isFinishing() || isDestroyed()) return;
                            openTransactionResult("SUCCESS", null, result.getTransactionId(),
                                    "INTERBANK", result.getAmount(), result.getFee(),
                                    result.getSourceAccountNumber(),
                                    result.getBankName() + " (" + result.getBankCode() + ")",
                                    result.getRecipientAccountNumber(), result.getDescription(),
                                    result.getAvailableBalanceAfter());
                        }

                        @Override
                        public void onError(String message) {
                            if (isFinishing() || isDestroyed()) return;
                            openTransactionResult("FAILED", message, buildReference("ERR-IBK"),
                                    "INTERBANK", amount, interbankFee, accountNumber,
                                    interbankBankName + " (" + interbankBankCode + ")",
                                    interbankRecipientAccount, description, 0L);
                        }
                    });
            return;
        }

        if ("TRANSFER".equals(type)) {
            new InternalTransferRepository().executeDemoInternalTransfer(
                    user.getUid(), transferId, accountId, accountNumber,
                    recipientUid, recipientAccountId, recipientAccountNumber,
                    recipientNameMasked, amount, description, faceVerified,
                    new InternalTransferRepository.Callback() {
                        @Override
                        public void onSuccess(InternalTransferRepository.Result result) {
                            if (isFinishing() || isDestroyed()) return;
                            openTransactionResult("SUCCESS", null, result.getTransferId(),
                                    "TRANSFER", result.getAmount(), 0L,
                                    result.getSourceAccountNumber(), recipientNameMasked,
                                    result.getRecipientAccountNumber(), result.getDescription(), 0L);
                        }

                        @Override
                        public void onError(String message) {
                            if (isFinishing() || isDestroyed()) return;
                            openTransactionResult("FAILED", message, buildReference("ERR"),
                                    "TRANSFER", amount, 0L, accountNumber, recipientNameMasked,
                                    recipientAccountNumber, description, 0L);
                        }
                    });
            return;
        }

        new CashTransactionRepository().executeDemoCashTransaction(
                user.getUid(), accountId, type, amount, faceVerified, description,
                new CashTransactionRepository.Callback() {
                    @Override
                    public void onSuccess(CashTransactionRepository.Result result) {
                        if (isFinishing() || isDestroyed()) return;
                        openTransactionResult("SUCCESS", null, result.getTransactionId(),
                                result.getType(), result.getAmount(), 0L,
                                result.getAccountNumber(), null, null,
                                result.getDescription(),
                                result.getBalanceAfter());
                    }

                    @Override
                    public void onError(String message) {
                        if (isFinishing() || isDestroyed()) return;
                        openTransactionResult("FAILED", message, buildReference("ERR"),
                                type, amount, 0L, accountNumber, null, null,
                                description, 0L);
                    }
                });
    }

    private void executeDemoTopUp(FirebaseUser user) {
        UtilityCheckoutRepository utilityRepository = new UtilityCheckoutRepository();
        utilityRepository.loadCatalog("TOPUP", new UtilityCheckoutRepository.CatalogCallback() {
            @Override
            public void onSuccess(List<UtilityCheckoutRepository.UtilityItem> items) {
                if (isFinishing() || isDestroyed()) return;
                UtilityCheckoutRepository.UtilityItem selected = null;
                if (items != null) {
                    for (UtilityCheckoutRepository.UtilityItem item : items) {
                        if (topUpItemId.equals(item.id)
                                && topUpProviderName.equals(item.providerName)
                                && item.priceVnd == amount) {
                            selected = item;
                            break;
                        }
                    }
                }
                if (selected == null) {
                    openTransactionResult("FAILED",
                            "Mệnh giá hoặc nhà mạng đã thay đổi. Vui lòng quay lại và chọn lại.",
                            buildReference("ERR-TOPUP"), "TOPUP", amount, 0L,
                            accountNumber, topUpProviderName, topUpPhoneNumber,
                            "Không thể xác minh danh mục nạp tiền.", 0L);
                    return;
                }

                Map<String, Object> details = new HashMap<>();
                details.put("phoneNumber", topUpPhoneNumber);
                utilityRepository.purchaseTopUpAfterOtp(user.getUid(), accountId, selected,
                        details, new UtilityCheckoutRepository.PaymentCallback() {
                            @Override
                            public void onSuccess(UtilityCheckoutRepository.PaymentResult result) {
                                if (isFinishing() || isDestroyed()) return;
                                String resultDescription = result.description
                                        + " • Mã đơn: " + result.orderId;
                                openTransactionResult("SUCCESS", null, result.transactionId,
                                        "TOPUP", result.amount, 0L, result.accountNumber,
                                        topUpProviderName, topUpPhoneNumber,
                                        resultDescription, result.availableBalanceAfter);
                            }

                            @Override
                            public void onError(String message) {
                                if (isFinishing() || isDestroyed()) return;
                                openTransactionResult("FAILED", message, buildReference("ERR-TOPUP"),
                                        "TOPUP", amount, 0L, accountNumber,
                                        topUpProviderName, topUpPhoneNumber, message, 0L);
                            }
                        });
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                openTransactionResult("FAILED", message, buildReference("ERR-TOPUP"),
                        "TOPUP", amount, 0L, accountNumber,
                        topUpProviderName, topUpPhoneNumber, message, 0L);
            }
        });
    }

    private void executeDemoCatalogUtility(FirebaseUser user) {
        UtilityCheckoutRepository utilityRepository = new UtilityCheckoutRepository();
        utilityRepository.loadCatalog(type, new UtilityCheckoutRepository.CatalogCallback() {
            @Override
            public void onSuccess(List<UtilityCheckoutRepository.UtilityItem> items) {
                if (isFinishing() || isDestroyed()) return;
                UtilityCheckoutRepository.UtilityItem selected = null;
                long requestedUnitPrice = "FLIGHT".equals(type)
                        && utilityDetails.get("farePriceVnd") instanceof Number
                        ? ((Number) utilityDetails.get("farePriceVnd")).longValue() : 0L;
                for (UtilityCheckoutRepository.UtilityItem item : items) {
                    long unitPrice = "FLIGHT".equals(type) ? requestedUnitPrice : item.priceVnd;
                    if (utilityItemId.equals(item.id)
                            && item.providerName.equals(utilityProviderName)
                            && unitPrice > 0L
                            && unitPrice * numberOfSeatsOrNights() == amount) {
                        selected = item;
                        break;
                    }
                }
                if (selected == null) {
                    openTransactionResult("FAILED",
                            "Dữ liệu chuyến bay, khách sạn, phim hoặc giá đã thay đổi. Vui lòng quay lại chọn lại.",
                            buildReference("ERR-BOOKING"), type, amount, 0L,
                            accountNumber, utilityProviderName, null,
                            "Không thể xác minh danh mục đặt chỗ.", 0L);
                    return;
                }

                utilityRepository.purchaseAfterOtp(user.getUid(), accountId, selected,
                        numberOfSeatsOrNights(), utilityDetails,
                        new UtilityCheckoutRepository.PaymentCallback() {
                            @Override
                            public void onSuccess(UtilityCheckoutRepository.PaymentResult result) {
                                if (isFinishing() || isDestroyed()) return;
                                String recipient;
                                String bookingSummary;
                                if ("FLIGHT".equals(type)) {
                                    recipient = stringUtilityDetail("flightCode") + " • "
                                            + stringUtilityDetail("fareClass");
                                    Object rawSeats = utilityDetails.get("seats");
                                    String seats = rawSeats instanceof List
                                            ? android.text.TextUtils.join(", ", (List<?>) rawSeats) : "";
                                    bookingSummary = stringUtilityDetail("originCity") + " → "
                                            + stringUtilityDetail("destinationCity")
                                            + " • " + stringUtilityDetail("travelDate")
                                            + " • " + stringUtilityDetail("departureTime")
                                            + "–" + stringUtilityDetail("arrivalTime")
                                            + " • Ghế " + seats;
                                } else if ("MOVIE".equals(type)) {
                                    recipient = stringUtilityDetail("cinemaName");
                                    Object rawSeats = utilityDetails.get("seats");
                                    String seats = rawSeats instanceof List
                                            ? android.text.TextUtils.join(", ", (List<?>) rawSeats) : "";
                                    bookingSummary = stringUtilityDetail("movieTitle")
                                            + " • " + recipient
                                            + " • " + stringUtilityDetail("showDate")
                                            + " " + stringUtilityDetail("showTime")
                                            + " • Ghế " + seats;
                                } else if ("HOTEL".equals(type)) {
                                    recipient = stringUtilityDetail("hotelName");
                                    bookingSummary = recipient + " • " + stringUtilityDetail("roomType")
                                            + " • " + stringUtilityDetail("checkInDate")
                                            + " đến " + stringUtilityDetail("checkOutDate")
                                            + " • " + utilityDetails.get("nightCount") + " đêm";
                                } else if ("GIFT".equals(type)) {
                                    recipient = stringUtilityDetail("recipientName");
                                    bookingSummary = "Voucher " + stringUtilityDetail("voucherName")
                                            + " • Người nhận: " + recipient
                                            + " • " + stringUtilityDetail("recipientPhone");
                                } else {
                                    recipient = stringUtilityDetail("insuredName");
                                    bookingSummary = "Bảo hiểm " + stringUtilityDetail("planName")
                                            + " • Người được bảo hiểm: " + recipient
                                            + " • Bắt đầu: " + stringUtilityDetail("coverageStartDate");
                                }
                                String resultDescription = bookingSummary
                                        + " • " + result.description
                                        + " • Mã đơn: " + result.orderId;
                                openTransactionResult("SUCCESS", null, result.transactionId,
                                        type, result.amount, 0L, result.accountNumber,
                                        recipient, null, resultDescription, result.availableBalanceAfter);
                            }

                            @Override
                            public void onError(String message) {
                                if (isFinishing() || isDestroyed()) return;
                                openTransactionResult("FAILED", message, buildReference("ERR-BOOKING"),
                                        type, amount, 0L, accountNumber,
                                        utilityProviderName, null, message, 0L);
                            }
                        });
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                openTransactionResult("FAILED", message, buildReference("ERR-BOOKING"),
                        type, amount, 0L, accountNumber,
                        utilityProviderName, null, message, 0L);
            }
        });
    }

    private void executeDemoShopCart(FirebaseUser user) {
        Object rawLines = utilityDetails == null ? null : utilityDetails.get("cartItems");
        Object rawAddress = utilityDetails == null ? null : utilityDetails.get("deliveryAddress");
        if (!(rawLines instanceof List) || !(rawAddress instanceof String)) {
            failShopCart("Thông tin giỏ hàng không hợp lệ.");
            return;
        }

        UtilityCheckoutRepository utilityRepository = new UtilityCheckoutRepository();
        utilityRepository.loadCatalog("SHOP", new UtilityCheckoutRepository.CatalogCallback() {
            @Override
            public void onSuccess(List<UtilityCheckoutRepository.UtilityItem> items) {
                if (isFinishing() || isDestroyed()) return;
                Map<String, UtilityCheckoutRepository.UtilityItem> byId = new HashMap<>();
                for (UtilityCheckoutRepository.UtilityItem item : items) byId.put(item.id, item);

                List<UtilityCheckoutRepository.ShopCartLine> cart = new ArrayList<>();
                java.util.Set<String> seen = new java.util.HashSet<>();
                long calculatedTotal = 0L;
                for (Object rawLine : (List<?>) rawLines) {
                    if (!(rawLine instanceof Map)) {
                        failShopCart("Dòng sản phẩm trong giỏ không hợp lệ.");
                        return;
                    }
                    Map<?, ?> line = (Map<?, ?>) rawLine;
                    Object rawId = line.get("itemId");
                    Object rawQuantity = line.get("quantity");
                    String itemId = rawId instanceof String ? (String) rawId : "";
                    int quantity = rawQuantity instanceof Number
                            ? ((Number) rawQuantity).intValue() : 0;
                    UtilityCheckoutRepository.UtilityItem item = byId.get(itemId);
                    if (item == null || quantity < 1 || quantity > 5 || !seen.add(itemId)) {
                        failShopCart("Một sản phẩm không còn khả dụng hoặc số lượng không hợp lệ.");
                        return;
                    }
                    cart.add(new UtilityCheckoutRepository.ShopCartLine(item, quantity));
                    calculatedTotal += item.priceVnd * quantity;
                }
                if (cart.isEmpty() || cart.size() > 3 || calculatedTotal != amount
                        || !cart.get(0).item.id.equals(utilityItemId)
                        || !cart.get(0).item.providerName.equals(utilityProviderName)) {
                    failShopCart("Giá trị hoặc danh mục giỏ hàng đã thay đổi. Vui lòng quay lại kiểm tra.");
                    return;
                }

                utilityRepository.purchaseShopCartAfterOtp(user.getUid(), accountId, cart,
                        (String) rawAddress, new UtilityCheckoutRepository.PaymentCallback() {
                            @Override
                            public void onSuccess(UtilityCheckoutRepository.PaymentResult result) {
                                if (isFinishing() || isDestroyed()) return;
                                ShopCartStore.clear(CashTransactionOtpActivity.this, user.getUid());
                                String resultDescription = "Thanh toán giỏ hàng • "
                                        + cart.size() + " mặt hàng khác nhau • "
                                        + result.description + " • Mã đơn: " + result.orderId;
                                openTransactionResult("SUCCESS", null, result.transactionId,
                                        "SHOP", result.amount, 0L, result.accountNumber,
                                        "TDT Shop", null, resultDescription,
                                        result.availableBalanceAfter);
                            }

                            @Override
                            public void onError(String message) {
                                if (isFinishing() || isDestroyed()) return;
                                failShopCart(message);
                            }
                        });
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                failShopCart(message);
            }
        });
    }

    private void failShopCart(String message) {
        openTransactionResult("FAILED", message, buildReference("ERR-SHOP"),
                "SHOP", amount, 0L, accountNumber, "TDT Shop", null, message, 0L);
    }

    private int numberOfSeatsOrNights() {
        if ("MOVIE".equals(type) || "FLIGHT".equals(type)) {
            Object raw = utilityDetails == null ? null : utilityDetails.get("seats");
            return raw instanceof List ? ((List<?>) raw).size() : 0;
        }
        if ("HOTEL".equals(type)) {
            Object raw = utilityDetails == null ? null : utilityDetails.get("nightCount");
            return raw instanceof Number ? ((Number) raw).intValue() : 0;
        }
        return 1;
    }

    private String stringUtilityDetail(String key) {
        if (utilityDetails == null) return "";
        Object value = utilityDetails.get(key);
        return value instanceof String ? (String) value : "";
    }

    private String maskPhone(String raw) {
        if (raw == null) return "••••";
        String digits = raw.replaceAll("\\D", "");
        return digits.length() <= 4 ? digits : "••••••" + digits.substring(digits.length() - 4);
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private boolean isValidInterbankAccount(String value) {
        if (isBlank(value)) return false;
        String digits = value.replaceAll("\\D", "");
        return digits.length() >= 6 && digits.length() <= 20 && digits.equals(value);
    }

    private long getSecurityAmount() {
        try {
            return "INTERBANK_TRANSFER".equals(type) ? Math.addExact(amount, interbankFee) : amount;
        } catch (ArithmeticException error) {
            return -1L;
        }
    }

    private String buildReference(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
    }

    private void openTransactionResult(String status, String errorMessage, String reference) {
        boolean interbank = "INTERBANK_TRANSFER".equals(type);
        String displayRecipientName = interbank
                ? interbankBankName + " (" + interbankBankCode + ")" : recipientNameMasked;
        String displayRecipientAccount = interbank
                ? interbankRecipientAccount : recipientAccountNumber;
        openTransactionResult(status, errorMessage, reference, null, amount,
                interbank ? interbankFee : 0L, accountNumber, displayRecipientName,
                displayRecipientAccount, description, 0L);
    }

    private void openTransactionResult(String status, String errorMessage, String reference,
                                       String resultType, long resultAmount, long resultFee,
                                       String senderAccount, String recipientName,
                                       String recipientAccount, String resultDescription,
                                       long balanceAfter) {
        if (isFinishing() || isDestroyed()) return;
        Intent intent = new Intent(this, TransactionResultActivity.class);
        intent.putExtra(TransactionResultActivity.EXTRA_STATUS, status);
        intent.putExtra(TransactionResultActivity.EXTRA_TYPE,
                resultType != null ? resultType : ("INTERBANK_TRANSFER".equals(type) ? "INTERBANK" : type));
        intent.putExtra(TransactionResultActivity.EXTRA_AMOUNT, resultAmount);
        intent.putExtra(TransactionResultActivity.EXTRA_FEE, resultFee);
        intent.putExtra(TransactionResultActivity.EXTRA_REFERENCE, reference);
        intent.putExtra(TransactionResultActivity.EXTRA_TIME,
                new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", new Locale("vi", "VN")).format(new Date()));
        intent.putExtra(TransactionResultActivity.EXTRA_SENDER_ACCOUNT, senderAccount);
        intent.putExtra(TransactionResultActivity.EXTRA_RECIPIENT_NAME, recipientName);
        intent.putExtra(TransactionResultActivity.EXTRA_RECIPIENT_ACCOUNT, recipientAccount);
        intent.putExtra(TransactionResultActivity.EXTRA_DESCRIPTION, resultDescription);
        intent.putExtra(TransactionResultActivity.EXTRA_ERROR_MESSAGE, errorMessage);
        intent.putExtra(TransactionResultActivity.EXTRA_BALANCE_AFTER, balanceAfter);
        startActivity(intent);
        finish();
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
