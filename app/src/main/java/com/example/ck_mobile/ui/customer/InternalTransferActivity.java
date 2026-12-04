package com.example.ck_mobile.ui.customer;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.example.ck_mobile.R;
import com.example.ck_mobile.model.BankAccount;
import com.example.ck_mobile.repository.AccountRepository;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;

import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;

public class InternalTransferActivity extends BaseSecureActivity {
    public static final String EXTRA_SOURCE_ACCOUNT_ID = "t26_source_account_id";

    private AccountRepository accountRepository;
    private BankAccount sourceAccount;
    private EditText recipientInput;
    private EditText descriptionInput;
    private TextView recipientNameView;
    private TextView recipientBankView;
    private TextView sourceNumberView;
    private TextView sourceBalanceView;
    private TextView amountView;
    private TextView amountWordsView;
    private TextView charCountView;
    private MaterialButton continueButton;

    private String recipientUid;
    private String recipientAccountId;
    private String recipientAccountNumber;
    private String recipientNameMasked;
    private long amount = 1_500_000L;
    private boolean lookupInProgress;

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_CUSTOMER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_internal_transfer);

        accountRepository = new AccountRepository();
        bindViews();
        loadSourceAccount();
    }

    private void bindViews() {
        recipientInput = findViewById(R.id.input_recipient_account);
        descriptionInput = findViewById(R.id.transfer_description);
        recipientNameView = findViewById(R.id.text_recipient_name);
        recipientBankView = findViewById(R.id.text_recipient_bank);
        sourceNumberView = findViewById(R.id.text_source_account_number);
        sourceBalanceView = findViewById(R.id.text_source_account_balance);
        amountView = findViewById(R.id.display_amount);
        amountWordsView = findViewById(R.id.amount_in_words);
        charCountView = findViewById(R.id.char_count);
        continueButton = findViewById(R.id.btn_continue);
        TextView demoNotice = findViewById(R.id.text_t26_demo_notice);
        if (demoNotice != null) demoNotice.setText(R.string.t26_demo_notice);

        if (recipientInput != null) {
            recipientInput.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    String entered = s == null ? "" : s.toString().replaceAll("\\D", "");
                    if (recipientAccountNumber != null && !recipientAccountNumber.equals(entered)) {
                        recipientUid = null;
                        recipientAccountId = null;
                        recipientAccountNumber = null;
                        recipientNameMasked = null;
                        View card = findViewById(R.id.recipient_verified_card);
                        if (card != null) card.setVisibility(View.GONE);
                    }
                }
                @Override public void afterTextChanged(Editable s) {}
            });
        }

        View lookup = findViewById(R.id.btn_lookup_recipient);
        if (lookup != null) lookup.setOnClickListener(v -> lookupRecipient());
        View clear = findViewById(R.id.btn_clear_recipient);
        if (clear != null) clear.setOnClickListener(v -> clearRecipient());
        View editAmount = findViewById(R.id.btn_edit_amount);
        if (editAmount != null) editAmount.setOnClickListener(v -> showAmountDialog());
        if (amountView != null) amountView.setOnClickListener(v -> showAmountDialog());

        View max = findViewById(R.id.btn_transfer_max);
        if (max != null) max.setOnClickListener(v -> {
            if (sourceAccount == null) return;
            amount = Math.max(0L, (long) sourceAccount.getBalance());
            bindAmount();
        });
        bindAmountChip(R.id.pill_500k, 500_000L);
        bindAmountChip(R.id.pill_1m, 1_000_000L);
        bindAmountChip(R.id.pill_2m, 2_000_000L);

        if (descriptionInput != null) {
            descriptionInput.setText("");
            descriptionInput.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    if (charCountView != null) {
                        int length = s == null ? 0 : s.length();
                        charCountView.setText(length + "/100");
                    }
                }
                @Override public void afterTextChanged(Editable s) {}
            });
        }

        View refreshDescription = findViewById(R.id.btn_refresh_description);
        if (refreshDescription != null) refreshDescription.setOnClickListener(v -> {
            if (descriptionInput != null) descriptionInput.setText("Chuyen tien noi bo TDT Bank");
        });

        View recentRecipients = findViewById(R.id.section_recent_recipients);
        if (recentRecipients != null) recentRecipients.setVisibility(View.GONE);

        if (continueButton != null) continueButton.setOnClickListener(v -> validateAndContinue());
        bindAmount();
    }

    private void loadSourceAccount() {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            finish();
            return;
        }
        String requestedId = getIntent().getStringExtra(EXTRA_SOURCE_ACCOUNT_ID);
        accountRepository.getCustomerAccounts(user.getUid(), new AccountRepository.AccountsCallback() {
            @Override
            public void onSuccess(List<BankAccount> accounts) {
                if (isFinishing() || isDestroyed()) return;
                sourceAccount = null;
                if (accounts != null) {
                    for (BankAccount account : accounts) {
                        if (!BankAccount.TYPE_CHECKING.equalsIgnoreCase(account.getAccountType())) continue;
                        if (requestedId == null || requestedId.equals(account.getAccountId())) {
                            sourceAccount = account;
                            break;
                        }
                    }
                }
                if (sourceAccount == null) {
                    Toast.makeText(InternalTransferActivity.this,
                            "Không tìm thấy tài khoản Checking nguồn.", Toast.LENGTH_LONG).show();
                    finish();
                    return;
                }
                if (sourceNumberView != null) {
                    sourceNumberView.setText(maskAccount(sourceAccount.getAccountNumber()));
                }
                if (sourceBalanceView != null) {
                    sourceBalanceView.setText("Khả dụng: " + formatVnd((long) sourceAccount.getBalance()));
                }
            }

            @Override
            public void onError(String message) {
                if (!isFinishing() && !isDestroyed()) {
                    Toast.makeText(InternalTransferActivity.this, message, Toast.LENGTH_LONG).show();
                    finish();
                }
            }
        });
    }

    private void lookupRecipient() {
        if (lookupInProgress) return;
        String raw = recipientInput == null || recipientInput.getText() == null
                ? "" : recipientInput.getText().toString();
        String number = raw.replaceAll("\\D", "");
        if (number.length() < 8 || number.length() > 16) {
            Toast.makeText(this, "Số tài khoản phải có từ 8 đến 16 chữ số.", Toast.LENGTH_SHORT).show();
            return;
        }
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            finish();
            return;
        }

        lookupInProgress = true;
        View lookup = findViewById(R.id.btn_lookup_recipient);
        if (lookup != null) lookup.setEnabled(false);
        FirebaseFirestore.getInstance().collection("account_lookup").document(number).get()
                .addOnSuccessListener(document -> {
                    lookupInProgress = false;
                    if (lookup != null) lookup.setEnabled(true);
                    if (isFinishing() || isDestroyed()) return;
                    String currentInput = recipientInput == null || recipientInput.getText() == null
                            ? "" : recipientInput.getText().toString().replaceAll("\\D", "");
                    if (!number.equals(currentInput)) return;
                    if (!document.exists()
                            || !Boolean.TRUE.equals(document.getBoolean("isDemo"))
                            || !"ACTIVE".equals(document.getString("status"))) {
                        clearRecipient();
                        Toast.makeText(this, "Không tìm thấy tài khoản TDT Bank demo đang hoạt động.", Toast.LENGTH_LONG).show();
                        return;
                    }

                    String owner = document.getString("ownerUid");
                    String accountId = document.getString("accountId");
                    if (owner == null || accountId == null || owner.equals(user.getUid())) {
                        clearRecipient();
                        Toast.makeText(this, "Không thể chuyển tiền cho chính tài khoản của bạn hoặc tài khoản không hợp lệ.", Toast.LENGTH_LONG).show();
                        return;
                    }

                    if (recipientInput != null) recipientInput.setText(number);
                    recipientUid = owner;
                    recipientAccountId = accountId;
                    recipientAccountNumber = number;
                    recipientNameMasked = document.getString("ownerNameMasked");
                    if (recipientNameMasked == null || recipientNameMasked.trim().isEmpty()) {
                        recipientNameMasked = "Khách hàng TDT Bank";
                    }
                    if (recipientNameView != null) recipientNameView.setText(recipientNameMasked);
                    if (recipientBankView != null) {
                        recipientBankView.setText("TDT Bank • STK " + maskAccount(number));
                    }
                    View card = findViewById(R.id.recipient_verified_card);
                    if (card != null) card.setVisibility(View.VISIBLE);
                    Toast.makeText(this, "Đã tìm thấy người nhận demo.", Toast.LENGTH_SHORT).show();
                })
                .addOnFailureListener(error -> {
                    lookupInProgress = false;
                    if (lookup != null) lookup.setEnabled(true);
                    if (!isFinishing() && !isDestroyed()) {
                        Toast.makeText(this, "Không thể tra cứu người nhận: " + error.getLocalizedMessage(), Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void clearRecipient() {
        recipientUid = null;
        recipientAccountId = null;
        recipientAccountNumber = null;
        recipientNameMasked = null;
        if (recipientInput != null) recipientInput.setText("");
        View card = findViewById(R.id.recipient_verified_card);
        if (card != null) card.setVisibility(View.GONE);
    }

    private void bindAmountChip(int viewId, long value) {
        View chip = findViewById(viewId);
        if (chip != null) chip.setOnClickListener(v -> {
            amount = value;
            bindAmount();
        });
    }

    private void showAmountDialog() {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setSingleLine(true);
        input.setHint("Số tiền VND");
        input.setText(amount > 0 ? String.valueOf(amount) : "");
        new AlertDialog.Builder(this)
                .setTitle("Nhập số tiền chuyển")
                .setView(input)
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Xác nhận", (dialog, which) -> {
                    String raw = input.getText() == null ? "" : input.getText().toString().trim();
                    try {
                        amount = raw.isEmpty() ? 0L : Long.parseLong(raw);
                        bindAmount();
                    } catch (NumberFormatException error) {
                        Toast.makeText(this, "Số tiền không hợp lệ.", Toast.LENGTH_SHORT).show();
                    }
                }).show();
    }

    private void bindAmount() {
        if (amountView != null) amountView.setText(amount > 0 ? formatVnd(amount) : "Nhập số tiền");
        if (amountWordsView != null) {
            amountWordsView.setText("Số dư khả dụng sẽ được kiểm tra lại khi xác nhận giao dịch.");
        }
    }

    private void validateAndContinue() {
        if (sourceAccount == null) {
            Toast.makeText(this, "Tài khoản nguồn đang được tải.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (recipientUid == null || recipientAccountId == null || recipientAccountNumber == null) {
            Toast.makeText(this, "Vui lòng tra cứu và xác nhận tài khoản người nhận.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (amount <= 0) {
            Toast.makeText(this, "Số tiền chuyển phải lớn hơn 0.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (amount > (long) sourceAccount.getBalance()) {
            Toast.makeText(this, "Số dư khả dụng hiện tại không đủ.", Toast.LENGTH_SHORT).show();
            return;
        }
        String description = descriptionInput == null || descriptionInput.getText() == null
                ? "" : descriptionInput.getText().toString().trim();
        if (description.length() > 100) {
            Toast.makeText(this, "Nội dung chuyển tiền tối đa 100 ký tự.", Toast.LENGTH_SHORT).show();
            return;
        }

        Intent intent = new Intent(this, TransferConfirmationActivity.class);
        intent.putExtra(TransferConfirmationActivity.EXTRA_SOURCE_ACCOUNT_ID, sourceAccount.getAccountId());
        intent.putExtra(TransferConfirmationActivity.EXTRA_SOURCE_ACCOUNT_NUMBER, sourceAccount.getAccountNumber());
        intent.putExtra(TransferConfirmationActivity.EXTRA_SOURCE_BALANCE, (long) sourceAccount.getBalance());
        intent.putExtra(TransferConfirmationActivity.EXTRA_RECIPIENT_UID, recipientUid);
        intent.putExtra(TransferConfirmationActivity.EXTRA_RECIPIENT_ACCOUNT_ID, recipientAccountId);
        intent.putExtra(TransferConfirmationActivity.EXTRA_RECIPIENT_ACCOUNT_NUMBER, recipientAccountNumber);
        intent.putExtra(TransferConfirmationActivity.EXTRA_RECIPIENT_NAME, recipientNameMasked);
        intent.putExtra(TransferConfirmationActivity.EXTRA_AMOUNT, amount);
        intent.putExtra(TransferConfirmationActivity.EXTRA_DESCRIPTION, description);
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
}
