package com.example.ck_mobile.ui.customer;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.example.ck_mobile.R;
import com.example.ck_mobile.model.BankAccount;
import com.example.ck_mobile.repository.AccountRepository;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class InterbankTransferActivity extends BaseSecureActivity {

    public static final String EXTRA_ACCOUNT_ID = "interbank_account_id";
    public static final String EXTRA_ACCOUNT_NUMBER = "interbank_account_number";
    public static final String EXTRA_AVAILABLE_BALANCE = "interbank_available_balance";

    private static final long DEFAULT_INTERBANK_FEE = 7000L;
    private static final int MIN_ACCOUNT_LENGTH = 6;
    private static final int MAX_ACCOUNT_LENGTH = 20;

    private String accountId;
    private String accountNumber;
    private long availableBalance;
    private boolean sourceLoaded;

    private String selectedBankCode;
    private String selectedBankName;
    private long bankFee = DEFAULT_INTERBANK_FEE;

    private FirebaseFirestore db;
    private final List<BankInfo> banks = new ArrayList<>();

    private LinearLayout bankDropdown;
    private TextView selectedBankNameText;
    private TextView selectedBankSubtitleText;
    private TextView sourceAccountText;
    private TextView availableBalanceText;
    private TextView bankFeeText;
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
        db = FirebaseFirestore.getInstance();

        initViews();
        loadSourceAccount();
        loadBanks();
    }

    private void initViews() {
        bankDropdown = findViewById(R.id.bank_dropdown);
        selectedBankNameText = findViewById(R.id.text_selected_bank_name);
        selectedBankSubtitleText = findViewById(R.id.text_selected_bank_subtitle);
        sourceAccountText = findViewById(R.id.text_interbank_source_account);
        availableBalanceText = findViewById(R.id.text_interbank_available_balance);
        bankFeeText = findViewById(R.id.text_interbank_fee);
        accountNumberInput = findViewById(R.id.account_number_input);
        amountInput = findViewById(R.id.amount_input);
        descriptionInput = findViewById(R.id.transfer_description);
        amountInWords = findViewById(R.id.amount_in_words);
        charCount = findViewById(R.id.char_count);
        totalPaymentDisplay = findViewById(R.id.total_payment_display);
        confirmButton = findViewById(R.id.btn_continue);

        if (accountNumberInput != null) {
            accountNumberInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
            accountNumberInput.setText("");
            accountNumberInput.setHint("Nhập số tài khoản nhận (mô phỏng)");
        }
        if (amountInput != null) amountInput.setText("");
        if (descriptionInput != null) descriptionInput.setText("");

        if (bankDropdown != null) bankDropdown.setOnClickListener(v -> showBankSelector());

        bindBankChip(R.id.chip_vietcombank, "VCB", "VIETCOMBANK");
        bindBankChip(R.id.chip_bidv, "BIDV");
        bindBankChip(R.id.chip_techcombank, "TCB", "TECHCOMBANK");
        bindBankChip(R.id.chip_mb_bank, "MB", "MBBANK", "MB BANK");

        bindAmountTag(R.id.tag_500k, 500_000L);
        bindAmountTag(R.id.tag_1m, 1_000_000L);
        bindAmountTag(R.id.tag_2m, 2_000_000L);
        bindAmountTag(R.id.tag_5m, 5_000_000L);

        View clearAmount = findViewById(R.id.btn_clear_amount);
        if (clearAmount != null) {
            clearAmount.setOnClickListener(v -> {
                if (amountInput != null) amountInput.setText("");
                updateAmountSummary();
            });
        }

        View transferAll = findViewById(R.id.btn_transfer_all);
        if (transferAll != null) {
            transferAll.setOnClickListener(v -> {
                long amount = Math.max(0L, availableBalance - Math.max(0L, bankFee));
                setAmount(amount);
            });
        }

        if (descriptionInput != null) {
            descriptionInput.setText("");
            descriptionInput.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    if (charCount != null) charCount.setText((s == null ? 0 : s.length()) + "/100");
                }
                @Override public void afterTextChanged(Editable s) {}
            });
            if (charCount != null) charCount.setText("0/100");
        }

        if (amountInput != null) {
            amountInput.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    updateAmountSummary();
                }
                @Override public void afterTextChanged(Editable s) {}
            });
        }

        if (confirmButton != null) {
            confirmButton.setEnabled(false);
            confirmButton.setOnClickListener(v -> proceedToConfirmation());
        }

        // The design reference contains a verification badge, but this task has no
        // receiving-bank API. Do not present a typed account number as verified.
        View verifiedCard = findViewById(R.id.recipient_verified_card);
        if (verifiedCard != null) verifiedCard.setVisibility(View.GONE);
        updateAmountSummary();
    }

    private void loadSourceAccount() {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            finish();
            return;
        }

        new AccountRepository().getCustomerAccounts(user.getUid(), new AccountRepository.AccountsCallback() {
            @Override
            public void onSuccess(List<BankAccount> accounts) {
                if (isFinishing() || isDestroyed()) return;
                BankAccount source = null;
                if (accounts != null) {
                    for (BankAccount item : accounts) {
                        if (!BankAccount.TYPE_CHECKING.equalsIgnoreCase(item.getAccountType())) continue;
                        if (!"ACTIVE".equalsIgnoreCase(item.getStatus())) continue;
                        if (accountId == null || accountId.equals(item.getAccountId())) {
                            source = item;
                            break;
                        }
                    }
                }
                if (source == null) {
                    Toast.makeText(InterbankTransferActivity.this,
                            "Không tìm thấy tài khoản Checking nguồn đang hoạt động.", Toast.LENGTH_LONG).show();
                    finish();
                    return;
                }

                double rawBalance = source.getBalance();
                long wholeBalance = (long) rawBalance;
                if (!Double.isFinite(rawBalance) || rawBalance != (double) wholeBalance || wholeBalance < 0L) {
                    Toast.makeText(InterbankTransferActivity.this,
                            "Số dư tài khoản nguồn không hợp lệ.", Toast.LENGTH_LONG).show();
                    finish();
                    return;
                }

                accountId = source.getAccountId();
                accountNumber = source.getAccountNumber();
                availableBalance = wholeBalance;
                sourceLoaded = true;

                if (sourceAccountText != null) sourceAccountText.setText(maskAccount(accountNumber));
                if (availableBalanceText != null) availableBalanceText.setText(formatVnd(availableBalance));
                updateAmountSummary();
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                Toast.makeText(InterbankTransferActivity.this,
                        "Không thể tải tài khoản nguồn: " + message, Toast.LENGTH_LONG).show();
                finish();
            }
        });
    }

    private void loadBanks() {
        db.collection("banks").get()
                .addOnSuccessListener(this, (QuerySnapshot snapshot) -> {
                    if (isFinishing() || isDestroyed()) return;
                    banks.clear();
                    if (snapshot != null) {
                        for (DocumentSnapshot document : snapshot.getDocuments()) {
                            Boolean active = document.getBoolean("active");
                            if (Boolean.FALSE.equals(active)) continue;

                            String code = firstNonBlank(
                                    document.getString("bankCode"),
                                    document.getString("code"),
                                    document.getId());
                            String name = firstNonBlank(
                                    document.getString("name"),
                                    document.getString("bankName"),
                                    code);
                            if (TextUtils.isEmpty(code) || TextUtils.isEmpty(name)) continue;
                            if (isOwnBank(code, name)) continue;

                            Number rawFee = document.get("fee") instanceof Number
                                    ? (Number) document.get("fee") : null;
                            long fee = DEFAULT_INTERBANK_FEE;
                            if (rawFee != null) {
                                double rawFeeValue = rawFee.doubleValue();
                                long wholeFee = rawFee.longValue();
                                if (Double.isFinite(rawFeeValue) && rawFeeValue == (double) wholeFee
                                        && wholeFee >= 0L) {
                                    fee = wholeFee;
                                }
                            }
                            banks.add(new BankInfo(code.trim(), name.trim(), fee));
                        }
                    }
                    finishBankLoading();
                })
                .addOnFailureListener(this, error -> {
                    if (isFinishing() || isDestroyed()) return;
                    useFallbackBanks();
                    Toast.makeText(this,
                            "Không tải được danh sách ngân hàng. Đang dùng danh sách demo có sẵn.",
                            Toast.LENGTH_LONG).show();
                });
    }

    private void finishBankLoading() {
        if (banks.isEmpty()) useFallbackBanks();
        Collections.sort(banks, (left, right) ->
                left.name.compareToIgnoreCase(right.name));
        if (!banks.isEmpty()) {
            BankInfo preferred = findBank("VCB", "VIETCOMBANK");
            selectBank(preferred != null ? preferred : banks.get(0));
        }
    }

    private void useFallbackBanks() {
        if (!banks.isEmpty()) return;
        banks.add(new BankInfo("VCB", "Vietcombank", DEFAULT_INTERBANK_FEE));
        banks.add(new BankInfo("BIDV", "BIDV", DEFAULT_INTERBANK_FEE));
        banks.add(new BankInfo("TCB", "Techcombank", DEFAULT_INTERBANK_FEE));
        banks.add(new BankInfo("MB", "MB Bank", DEFAULT_INTERBANK_FEE));
        banks.add(new BankInfo("ACB", "ACB", DEFAULT_INTERBANK_FEE));
        Collections.sort(banks, (left, right) -> left.name.compareToIgnoreCase(right.name));
        if (selectedBankNameText != null) {
            BankInfo preferred = findBank("VCB", "VIETCOMBANK");
            selectBank(preferred != null ? preferred : banks.get(0));
        }
    }

    private boolean isOwnBank(String code, String name) {
        String normalized = (code + " " + name).toUpperCase(Locale.ROOT);
        return normalized.contains("TDT") || normalized.contains("TDT BANK");
    }

    private String firstNonBlank(String first, String second, String fallback) {
        if (!TextUtils.isEmpty(first) && !first.trim().isEmpty()) return first;
        if (!TextUtils.isEmpty(second) && !second.trim().isEmpty()) return second;
        return fallback;
    }

    private void showBankSelector() {
        if (banks.isEmpty()) {
            Toast.makeText(this, "Danh sách ngân hàng chưa sẵn sàng.", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] labels = new String[banks.size()];
        for (int i = 0; i < banks.size(); i++) {
            BankInfo bank = banks.get(i);
            labels[i] = bank.name + " (" + bank.code + ") • Phí " + formatVnd(bank.fee);
        }
        new AlertDialog.Builder(this)
                .setTitle("Chọn ngân hàng nhận")
                .setItems(labels, (dialog, which) -> {
                    if (which >= 0 && which < banks.size()) selectBank(banks.get(which));
                })
                .setNegativeButton("Đóng", null)
                .show();
    }

    private void bindBankChip(int viewId, String... aliases) {
        View chip = findViewById(viewId);
        if (chip == null) return;
        chip.setOnClickListener(v -> {
            BankInfo match = findBank(aliases);
            if (match != null) {
                selectBank(match);
            } else {
                showBankSelector();
            }
        });
    }

    private BankInfo findBank(String... aliases) {
        for (BankInfo bank : banks) {
            String code = bank.code.toUpperCase(Locale.ROOT);
            String name = bank.name.toUpperCase(Locale.ROOT);
            for (String alias : aliases) {
                String normalized = alias.toUpperCase(Locale.ROOT);
                if (code.equals(normalized) || name.contains(normalized)) return bank;
            }
        }
        return null;
    }

    private void selectBank(BankInfo bank) {
        selectedBankCode = bank.code;
        selectedBankName = bank.name;
        bankFee = bank.fee;
        if (selectedBankNameText != null) selectedBankNameText.setText(bank.name);
        if (selectedBankSubtitleText != null) {
            selectedBankSubtitleText.setText("Mã ngân hàng: " + bank.code + " • Mô phỏng");
        }
        if (bankFeeText != null) bankFeeText.setText(formatVnd(bankFee));
        updateBankChipSelection();
        updateAmountSummary();
    }

    private void updateBankChipSelection() {
        updateBankChip(R.id.chip_vietcombank, findBank("VCB", "VIETCOMBANK"));
        updateBankChip(R.id.chip_bidv, findBank("BIDV"));
        updateBankChip(R.id.chip_techcombank, findBank("TCB", "TECHCOMBANK"));
        updateBankChip(R.id.chip_mb_bank, findBank("MB", "MBBANK", "MB BANK"));
    }

    private void updateBankChip(int viewId, BankInfo bank) {
        View chip = findViewById(viewId);
        if (chip == null) return;
        boolean selected = bank != null && bank.code.equalsIgnoreCase(selectedBankCode);
        chip.setBackgroundResource(selected
                ? R.drawable.bg_bank_chip_selected : R.drawable.bg_bank_chip_inactive);
    }

    private void bindAmountTag(int viewId, long value) {
        View tag = findViewById(viewId);
        if (tag != null) tag.setOnClickListener(v -> setAmount(value));
    }

    private void setAmount(long amount) {
        if (amountInput != null) amountInput.setText(amount > 0 ? String.valueOf(amount) : "");
        updateAmountSummary();
    }

    private long readAmount() {
        if (amountInput == null || amountInput.getText() == null) return 0L;
        String value = amountInput.getText().toString().trim().replace(",", "").replace(".", "");
        if (value.isEmpty()) return 0L;
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException error) {
            return -1L;
        }
    }

    private long totalFor(long amount) {
        try {
            return Math.addExact(amount, bankFee);
        } catch (ArithmeticException error) {
            return Long.MAX_VALUE;
        }
    }

    private void updateAmountSummary() {
        long amount = readAmount();
        long total = amount > 0 ? totalFor(amount) : Math.max(0L, bankFee);

        if (amountInWords != null) {
            amountInWords.setText(amount > 0 ? "Số tiền chuyển: " + formatVnd(amount) : "");
        }
        if (totalPaymentDisplay != null) totalPaymentDisplay.setText(formatVnd(total));

        boolean valid = sourceLoaded && selectedBankCode != null
                && amount > 0 && total >= amount && total <= availableBalance;
        if (confirmButton != null) confirmButton.setEnabled(valid);
    }

    private void proceedToConfirmation() {
        if (!sourceLoaded || TextUtils.isEmpty(accountId) || TextUtils.isEmpty(accountNumber)) {
            Toast.makeText(this, "Tài khoản nguồn đang được tải.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (TextUtils.isEmpty(selectedBankCode) || TextUtils.isEmpty(selectedBankName)) {
            Toast.makeText(this, "Vui lòng chọn ngân hàng nhận.", Toast.LENGTH_SHORT).show();
            return;
        }

        String recipientAccountRaw = accountNumberInput == null || accountNumberInput.getText() == null
                ? "" : accountNumberInput.getText().toString().trim();
        String recipientAccount = recipientAccountRaw.replaceAll("\\D", "");
        if (!recipientAccountRaw.equals(recipientAccount)
                || recipientAccount.length() < MIN_ACCOUNT_LENGTH
                || recipientAccount.length() > MAX_ACCOUNT_LENGTH) {
            Toast.makeText(this, "Số tài khoản nhận phải gồm 6–20 chữ số.", Toast.LENGTH_SHORT).show();
            return;
        }

        long amount = readAmount();
        if (amount <= 0L) {
            Toast.makeText(this, "Số tiền chuyển không hợp lệ.", Toast.LENGTH_SHORT).show();
            return;
        }
        long total = totalFor(amount);
        if (total < amount || total > availableBalance) {
            Toast.makeText(this, "Số dư khả dụng không đủ để thanh toán cả phí.", Toast.LENGTH_SHORT).show();
            return;
        }

        String description = descriptionInput == null || descriptionInput.getText() == null
                ? "" : descriptionInput.getText().toString().trim();
        if (description.length() > 100) {
            Toast.makeText(this, "Nội dung chuyển tiền tối đa 100 ký tự.", Toast.LENGTH_SHORT).show();
            return;
        }

        Intent intent = new Intent(this, CashTransactionOtpActivity.class);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_ACCOUNT_ID, accountId);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_ACCOUNT_NUMBER, accountNumber);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_TYPE, "INTERBANK_TRANSFER");
        intent.putExtra(CashTransactionOtpActivity.EXTRA_AMOUNT, amount);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_FEE, bankFee);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_BANK_CODE, selectedBankCode);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_BANK_NAME, selectedBankName);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_INTERBANK_RECIPIENT_ACCOUNT, recipientAccount);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_TRANSFER_ID,
                "IBK_" + UUID.randomUUID().toString().replace("-", ""));
        intent.putExtra(CashTransactionOtpActivity.EXTRA_DESCRIPTION, description);
        startActivity(intent);
    }

    private String formatVnd(long value) {
        return NumberFormat.getNumberInstance(new Locale("vi", "VN")).format(value) + " đ";
    }

    private String maskAccount(String raw) {
        if (raw == null || raw.trim().isEmpty()) return "••••";
        String digits = raw.replaceAll("\\D", "");
        return digits.length() <= 4 ? digits : "•••• " + digits.substring(digits.length() - 4);
    }

    private static final class BankInfo {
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
