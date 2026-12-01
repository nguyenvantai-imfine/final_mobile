package com.example.ck_mobile.ui.customer;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.example.ck_mobile.R;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * T31: Chuyển tiền liên ngân hàng
 * - Danh sách ngân hàng từ Firestore collection banks
 * - Mã ngân hàng, phí chuyển khoản
 * - OTP/face verification như T26
 * - Demo-only: không thực sự kết nối Napas 24/7
 */
public class InterbankTransferActivity extends BaseSecureActivity {

    public static final String EXTRA_ACCOUNT_ID = "interbank_account_id";
    public static final String EXTRA_ACCOUNT_NUMBER = "interbank_account_number";
    public static final String EXTRA_AVAILABLE_BALANCE = "interbank_available_balance";

    private static final long DEFAULT_INTERBANK_FEE = 7000L;

    private String accountId;
    private String accountNumber;
    private long availableBalance;

    private String selectedBankCode;
    private String selectedBankName;
    private long bankFee = DEFAULT_INTERBANK_FEE;

    private FirebaseFirestore db;
    private List<BankInfo> banks = new ArrayList<>();

    // UI components
    private LinearLayout bankDropdown;
    private TextView selectedBankNameText;
    private EditText accountNumberInput;
    private EditText amountInput;
    private EditText descriptionInput;
    private TextView amountInWords;
    private TextView charCount;
    private TextView totalPaymentDisplay;
    private Button confirmButton;

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_CUSTOMER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_interbank_transfer);

        accountId = getIntent().getStringExtra(EXTRA_ACCOUNT_ID);
        accountNumber = getIntent().getStringExtra(EXTRA_ACCOUNT_NUMBER);
        availableBalance = getIntent().getLongExtra(EXTRA_AVAILABLE_BALANCE, 0L);

        db = FirebaseFirestore.getInstance();
        initViews();
        loadBanks();
    }

    private void initViews() {
        bankDropdown = findViewById(R.id.bank_dropdown);
        selectedBankNameText = findViewById(R.id.bank_vietcombank); // Using the TextView in the dropdown
        accountNumberInput = findViewById(R.id.account_number_input);
        amountInput = findViewById(R.id.amount_input);
        descriptionInput = findViewById(R.id.transfer_description);
        amountInWords = findViewById(R.id.amount_in_words);
        charCount = findViewById(R.id.char_count);
        totalPaymentDisplay = findViewById(R.id.total_payment_display);
        confirmButton = findViewById(R.id.btn_continue);

        // Bank dropdown click
        if (bankDropdown != null) {
            bankDropdown.setOnClickListener(v -> showBankSelector());
        }

        // Bank chips
        findViewById(R.id.chip_vietcombank).setOnClickListener(v -> selectBankByIndex(0));
        findViewById(R.id.chip_bidv).setOnClickListener(v -> selectBankByIndex(1));
        findViewById(R.id.chip_techcombank).setOnClickListener(v -> selectBankByIndex(2));
        findViewById(R.id.chip_mb_bank).setOnClickListener(v -> selectBankByIndex(3));

        // Quick amount tags
        findViewById(R.id.tag_500k).setOnClickListener(v -> setAmount(500000));
        findViewById(R.id.tag_1m).setOnClickListener(v -> setAmount(1000000));
        findViewById(R.id.tag_2m).setOnClickListener(v -> setAmount(2000000));
        findViewById(R.id.tag_5m).setOnClickListener(v -> setAmount(5000000));

        // Clear amount
        findViewById(R.id.btn_clear_amount).setOnClickListener(v -> {
            amountInput.setText("");
            updateAmountSummary();
        });

        // Transfer all
        findViewById(R.id.btn_transfer_all).setOnClickListener(v -> {
            if (bankFee > 0 && availableBalance > bankFee) {
                setAmount(availableBalance - bankFee);
            } else {
                setAmount(availableBalance);
            }
        });

        // Description char count
        descriptionInput.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                int len = s.toString().length();
                charCount.setText(len + "/100");
            }

            @Override
            public void afterTextChanged(android.text s) {}
        });

        // Amount change listener
        amountInput.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                updateAmountSummary();
            }

            @Override
            public void afterTextChanged(android.text s) {}
        });

        // Confirm button
        confirmButton.setOnClickListener(v -> proceedToConfirmation());

        // Back button
        findViewById(R.id.toolbar).setOnClickListener(v -> finish());
    }

    private void loadBanks() {
        db.collection("banks")
                .get()
                .addOnSuccessListener(this, (QuerySnapshot snapshot) -> {
                    if (snapshot != null && !snapshot.isEmpty()) {
                        banks.clear();
                        for (DocumentSnapshot doc : snapshot.getDocuments()) {
                            String code = doc.getString("bankCode");
                            String name = doc.getString("name");
                            Long fee = doc.getLong("fee");
                            if (code != null && name != null) {
                                banks.add(new BankInfo(code, name, fee != null ? fee : DEFAULT_INTERBANK_FEE));
                            }
                        }
                        // Select first bank by default
                        if (!banks.isEmpty()) {
                            selectBank(banks.get(0));
                        }
                    }
                })
                .addOnFailureListener(this, e -> {
                    Toast.makeText(this, "Không thể tải danh sách ngân hàng", Toast.LENGTH_SHORT).show();
                });
    }

    private void showBankSelector() {
        // Simple implementation: show chips
        // In production, use a proper dialog or bottom sheet
        Toast.makeText(this, "Chọn ngân hàng từ danh sách (demo)", Toast.LENGTH_SHORT).show();
    }

    private void selectBankByIndex(int index) {
        if (index >= 0 && index < banks.size()) {
            selectBank(banks.get(index));
        }
    }

    private void selectBank(BankInfo bank) {
        selectedBankCode = bank.code;
        selectedBankName = bank.name;
        bankFee = bank.fee;

        if (selectedBankNameText != null) {
            selectedBankNameText.setText(bank.name);
        }

        updateAmountSummary();
    }

    private void setAmount(long amount) {
        amountInput.setText(String.valueOf(amount));
        updateAmountSummary();
    }

    private void updateAmountSummary() {
        String amountStr = amountInput.getText() != null ? amountInput.getText().toString().trim() : "";
        long amount = 0;
        try {
            if (!amountStr.isEmpty()) {
                amount = Long.parseLong(amountStr);
            }
        } catch (NumberFormatException e) {
            amount = 0;
        }

        // Update amount in words
        if (amountInWords != null) {
            amountInWords.setText(amount > 0 ? convertToWords(amount) : "");
        }

        // Update total payment display
        long total = amount + bankFee;
        if (totalPaymentDisplay != null) {
            totalPaymentDisplay.setText(formatVnd(total));
        }

        // Enable/disable confirm
        if (confirmButton != null) {
            confirmButton.setEnabled(amount > 0 && total <= availableBalance);
        }
    }

    private void proceedToConfirmation() {
        String recipientAccount = accountNumberInput.getText() != null 
                ? accountNumberInput.getText().toString().trim() : "";
        String amountStr = amountInput.getText() != null 
                ? amountInput.getText().toString().trim() : "";
        String description = descriptionInput.getText() != null 
                ? descriptionInput.getText().toString().trim() : "";

        if (TextUtils.isEmpty(selectedBankCode)) {
            Toast.makeText(this, "Vui lòng chọn ngân hàng nhận", Toast.LENGTH_SHORT).show();
            return;
        }
        if (TextUtils.isEmpty(recipientAccount)) {
            Toast.makeText(this, "Vui lòng nhập số tài khoản nhận", Toast.LENGTH_SHORT).show();
            return;
        }
        if (TextUtils.isEmpty(amountStr)) {
            Toast.makeText(this, "Vui lòng nhập số tiền chuyển", Toast.LENGTH_SHORT).show();
            return;
        }

        long amount;
        try {
            amount = Long.parseLong(amountStr);
        } catch (NumberFormatException e) {
            Toast.makeText(this, "Số tiền không hợp lệ", Toast.LENGTH_SHORT).show();
            return;
        }

        if (amount <= 0) {
            Toast.makeText(this, "Số tiền phải lớn hơn 0", Toast.LENGTH_SHORT).show();
            return;
        }

        long total = amount + bankFee;
        if (total > availableBalance) {
            Toast.makeText(this, "Số dư không đủ (bao gồm phí)", Toast.LENGTH_SHORT).show();
            return;
        }

        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            Toast.makeText(this, "Phiên đăng nhập hết hạn", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        // Proceed to OTP/face verification
        Intent intent = new Intent(this, CashTransactionOtpActivity.class);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_ACCOUNT_ID, accountId);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_ACCOUNT_NUMBER, accountNumber);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_TYPE, "INTERBANK_TRANSFER");
        intent.putExtra(CashTransactionOtpActivity.EXTRA_AMOUNT, total);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_DESCRIPTION, description);
        intent.putExtra("EXTRA_BANK_CODE", selectedBankCode);
        intent.putExtra("EXTRA_BANK_NAME", selectedBankName);
        intent.putExtra("EXTRA_RECIPIENT_ACCOUNT", recipientAccount);
        intent.putExtra("EXTRA_FEE", bankFee);
        startActivity(intent);
    }

    private String formatVnd(long value) {
        return NumberFormat.getNumberInstance(new Locale("vi", "VN")).format(value) + " đ";
    }

    private String convertToWords(long amount) {
        // Simple Vietnamese number to words conversion
        // For demo purposes only
        if (amount == 0) return "không đồng";
        
        String[] units = {"", "nghìn", "triệu", "tỷ"};
        String[] digits = {"không", "một", "hai", "ba", "bốn", "năm", "sáu", "bảy", "tám", "chín"};
        
        StringBuilder result = new StringBuilder();
        int unitIndex = 0;
        
        while (amount > 0) {
            int chunk = (int) (amount % 1000);
            if (chunk > 0) {
                if (result.length() > 0) {
                    result.insert(0, " ");
                }
                result.insert(0, units[unitIndex]);
                result.insert(0, " ");
                result.insert(0, convertChunkToWords(chunk, digits));
            }
            amount /= 1000;
            unitIndex++;
        }
        
        return result.toString().trim() + " đồng";
    }

    private String convertChunkToWords(int chunk, String[] digits) {
        if (chunk == 0) return "";
        
        StringBuilder result = new StringBuilder();
        int hundreds = chunk / 100;
        int tens = (chunk % 100) / 10;
        int ones = chunk % 10;
        
        if (hundreds > 0) {
            result.append(digits[hundreds]).append(" trăm");
            if (tens > 0 || ones > 0) result.append(" ");
        }
        
        if (tens >= 2) {
            result.append(digits[tens]).append(" mươi");
            if (ones > 0) result.append(" ").append(digits[ones]);
        } else if (tens == 1) {
            result.append("mười");
            if (ones > 0) result.append(" ").append(digits[ones]);
        } else if (ones > 0) {
            result.append(digits[ones]);
        }
        
        return result.toString();
    }

    private static class BankInfo {
        final String code;
        final String name;
        final long fee;

        BankInfo(String code, String name, long fee) {
            this.code = code;
            this.name = name;
            this.fee = fee;
        }
    }
}
