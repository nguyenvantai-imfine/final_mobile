package com.example.ck_mobile.ui.customer;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.example.ck_mobile.R;
import com.example.ck_mobile.model.BankAccount;
import com.example.ck_mobile.repository.AccountRepository;
import com.example.ck_mobile.repository.UtilityBillRepository;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseUser;

import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * T38: Firestore-seeded electricity / water bill lookup and demo payment.
 * No external utility API is called. T36 will add demo OTP and payment history.
 */
public class UtilityBillPaymentActivity extends BaseSecureActivity {
    public static final String EXTRA_SERVICE_ID = "utility_bill_service_id";

    private static final String ELECTRIC_SERVICE = "ELEC_EVNHCMC";
    private static final String WATER_SERVICE = "WATER_SAWACO";
    private static final String INTERNET_SERVICE = "BILL_INTERNET";
    private static final String TUITION_SERVICE = "BILL_TUITION";
    private static final String TV_SERVICE = "BILL_TV";
    private static final String ELECTRIC_CODE = "DEMO-ELECTRIC-001";
    private static final String WATER_CODE = "DEMO-WATER-001";
    private static final String INTERNET_CODE = "DEMO-INTERNET-001";
    private static final String TUITION_CODE = "DEMO-TUITION-001";
    private static final String TV_CODE = "DEMO-TV-001";

    private String serviceId;
    private String uid;
    private AccountRepository accountRepository;
    private UtilityBillRepository billRepository;
    private BankAccount checkingAccount;
    private UtilityBillRepository.BillRecord currentBill;

    private EditText customerCodeInput;
    private TextView lookupStatus;
    private View billInfoCard;
    private MaterialButton payButton;
    private boolean loading;
    private boolean paying;

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_CUSTOMER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        serviceId = getIntent().getStringExtra(EXTRA_SERVICE_ID);
        final boolean electric = ELECTRIC_SERVICE.equals(serviceId);
        final boolean water = WATER_SERVICE.equals(serviceId);
        final boolean internet = INTERNET_SERVICE.equals(serviceId);
        final boolean tuition = TUITION_SERVICE.equals(serviceId);
        final boolean television = TV_SERVICE.equals(serviceId);
        if (!electric && !water && !internet && !tuition && !television) {
            Toast.makeText(this, "Loại hóa đơn không hợp lệ.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        setContentView(electric
                ? R.layout.activity_electric_bill_payment
                : internet ? R.layout.activity_internet_bill_payment
                : tuition ? R.layout.activity_tuition_bill_payment
                : television ? R.layout.activity_tv_bill_payment
                : R.layout.activity_water_bill_payment);

        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            finish();
            return;
        }
        uid = user.getUid();
        accountRepository = new AccountRepository();
        billRepository = new UtilityBillRepository();

        customerCodeInput = findViewById(electric
                ? R.id.customer_code_input : R.id.water_customer_code_input);
        lookupStatus = findViewById(R.id.tv_bill_lookup_status);
        billInfoCard = findViewById(R.id.bill_info_card);
        payButton = findViewById(electric
                ? R.id.btn_pay_bill : R.id.btn_pay_water_bill);

        if (billInfoCard != null) billInfoCard.setVisibility(View.GONE);
        if (customerCodeInput != null) customerCodeInput.setText("");
        if (payButton != null) {
            payButton.setText("Tra cứu hóa đơn");
            payButton.setEnabled(false);
            payButton.setOnClickListener(v -> onPrimaryAction());
        }

        View providerAlternative = (internet || tuition || television) ? null : findViewById(electric
                ? R.id.provider_south : R.id.provider_dongnai);
        if (providerAlternative != null) providerAlternative.setVisibility(View.GONE);

        View backButton = findViewById(R.id.btn_back);
        if (backButton != null) backButton.setOnClickListener(v -> finish());

        View scanButton = findViewById(electric
                ? R.id.btn_scan_bill : R.id.btn_scan_water_bill);
        if (scanButton != null) {
            scanButton.setOnClickListener(v -> Toast.makeText(this,
                    "Quét mã chưa được bật trong bản demo. Vui lòng nhập mã hóa đơn.",
                    Toast.LENGTH_SHORT).show());
        }
        View clearButton = findViewById(R.id.btn_clear_code);
        if (clearButton != null) clearButton.setOnClickListener(v -> {
            if (customerCodeInput != null) customerCodeInput.setText("");
        });

        if (customerCodeInput != null) {
            customerCodeInput.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    currentBill = null;
                    if (billInfoCard != null) billInfoCard.setVisibility(View.GONE);
                    if (payButton != null) payButton.setText("Tra cứu hóa đơn");
                    setStatus("Nhập mã khách hàng để tra cứu hóa đơn demo.");
                    updateButtonState();
                }
                @Override public void afterTextChanged(Editable s) {}
            });
        }

        String sampleCode = electric ? ELECTRIC_CODE : water ? WATER_CODE
                : internet ? INTERNET_CODE : tuition ? TUITION_CODE : TV_CODE;
        setStatus("Nhập mã mẫu: " + sampleCode);
        loadCheckingAccount();
    }

    private void loadCheckingAccount() {
        accountRepository.getCustomerAccounts(uid, new AccountRepository.AccountsCallback() {
            @Override
            public void onSuccess(List<BankAccount> accounts) {
                if (isFinishing() || isDestroyed()) return;
                checkingAccount = null;
                if (accounts != null) {
                    for (BankAccount account : accounts) {
                        if (BankAccount.TYPE_CHECKING.equalsIgnoreCase(account.getAccountType())
                                && "ACTIVE".equalsIgnoreCase(account.getStatus())) {
                            checkingAccount = account;
                            break;
                        }
                    }
                }
                if (checkingAccount == null) {
                    setStatus("Không tìm thấy tài khoản Checking ACTIVE.");
                    Toast.makeText(UtilityBillPaymentActivity.this,
                            "Bạn cần tài khoản Checking ACTIVE để thanh toán.", Toast.LENGTH_LONG).show();
                } else {
                    bindSourceAccount();
                    setStatus("Đã sẵn sàng tra cứu hóa đơn demo.");
                }
                updateButtonState();
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                setStatus("Không tải được tài khoản thanh toán.");
                Toast.makeText(UtilityBillPaymentActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void bindSourceAccount() {
        boolean electric = ELECTRIC_SERVICE.equals(serviceId);
        TextView number = findViewById(electric
                ? R.id.tv_bill_source_account : R.id.tv_water_source_account);
        TextView balance = findViewById(electric
                ? R.id.tv_bill_available_balance : R.id.tv_water_available_balance);
        if (number != null) number.setText("•••• " + lastFour(checkingAccount.getAccountNumber()));
        if (balance != null) balance.setText(formatVnd((long) checkingAccount.getAvailableBalance()));
    }

    private void onPrimaryAction() {
        if (loading || paying || checkingAccount == null || customerCodeInput == null) return;
        if (currentBill == null) {
            lookupBill();
        } else {
            confirmPayment();
        }
    }

    private void lookupBill() {
        String customerCode = customerCodeInput.getText() == null
                ? "" : customerCodeInput.getText().toString().trim();
        if (customerCode.length() < 5 || customerCode.length() > 40) {
            setStatus("Mã khách hàng phải có từ 5 đến 40 ký tự.");
            return;
        }

        loading = true;
        updateButtonState();
        setStatus("Đang tra cứu hóa đơn từ Firestore...");
        billRepository.findUnpaidBill(uid, serviceId, customerCode,
                new UtilityBillRepository.LookupCallback() {
                    @Override
                    public void onSuccess(UtilityBillRepository.BillRecord bill) {
                        if (isFinishing() || isDestroyed()) return;
                        loading = false;
                        currentBill = bill;
                        bindBill(bill);
                        if (billInfoCard != null) billInfoCard.setVisibility(View.VISIBLE);
                        if (payButton != null) payButton.setText("Thanh toán hóa đơn");
                        setStatus("Đã tìm thấy hóa đơn demo chưa thanh toán.");
                        updateButtonState();
                    }

                    @Override
                    public void onError(String message) {
                        if (isFinishing() || isDestroyed()) return;
                        loading = false;
                        currentBill = null;
                        if (billInfoCard != null) billInfoCard.setVisibility(View.GONE);
                        if (payButton != null) payButton.setText("Tra cứu hóa đơn");
                        setStatus(message);
                        updateButtonState();
                    }
                });
    }

    private void bindBill(UtilityBillRepository.BillRecord bill) {
        TextView amount = findViewById(R.id.tv_bill_amount);
        TextView period = findViewById(R.id.tv_bill_period);
        if (amount != null) amount.setText(formatVnd(bill.total));
        if (period != null) period.setText(bill.period);

        if (ELECTRIC_SERVICE.equals(serviceId)) {
            setText(R.id.tv_bill_owner, bill.customerName);
            setText(R.id.tv_bill_address, bill.address);
            setText(R.id.tv_bill_due, formatDate(bill.dueDate));
        } else if (INTERNET_SERVICE.equals(serviceId)) {
            setText(R.id.tv_water_due_date, formatDate(bill.dueDate));
            setText(R.id.tv_water_customer_name, bill.customerName);
            setText(R.id.tv_water_meter_code, bill.address);
            setText(R.id.tv_water_consumption, bill.packageName);
            setText(R.id.tv_water_provider, bill.providerName);
        } else {
            setText(R.id.tv_water_due_date, formatDate(bill.dueDate));
            setText(R.id.tv_water_customer_name, bill.customerName);
            setText(R.id.tv_water_meter_code, bill.meterCode);
            setText(R.id.tv_water_consumption, bill.consumption);
            setText(R.id.tv_water_provider, bill.providerName);
        }
    }

    private void confirmPayment() {
        if (currentBill == null || checkingAccount == null) return;
        new AlertDialog.Builder(this)
                .setTitle("Xác nhận thanh toán hóa đơn demo")
                .setMessage("Nhà cung cấp: " + currentBill.providerName
                        + "\nMã khách hàng: " + currentBill.customerCode
                        + "\nKỳ hóa đơn: " + currentBill.period
                        + "\nSố tiền: " + formatVnd(currentBill.total)
                        + "\nNguồn tiền: Checking •••• " + lastFour(checkingAccount.getAccountNumber())
                        + "\n\nĐây là giao dịch mô phỏng. Không kết nối nhà cung cấp thật.")
                .setNegativeButton("Kiểm tra lại", null)
                .setPositiveButton("Xác nhận thanh toán", (dialog, which) -> payBill())
                .show();
    }

    private void payBill() {
        if (currentBill == null || checkingAccount == null || paying) return;
        paying = true;
        updateButtonState();
        setStatus("Đang ghi nhận thanh toán demo nguyên tử...");
        billRepository.payDemoBill(uid, checkingAccount.getAccountId(), currentBill,
                new UtilityBillRepository.PaymentCallback() {
                    @Override
                    public void onSuccess(UtilityBillRepository.PaymentResult result) {
                        if (isFinishing() || isDestroyed()) return;
                        paying = false;
                        openResult(result);
                    }

                    @Override
                    public void onError(String message) {
                        if (isFinishing() || isDestroyed()) return;
                        paying = false;
                        setStatus(message);
                        updateButtonState();
                        Toast.makeText(UtilityBillPaymentActivity.this, message, Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void openResult(UtilityBillRepository.PaymentResult result) {
        Intent intent = new Intent(this, TransactionResultActivity.class);
        intent.putExtra(TransactionResultActivity.EXTRA_STATUS, "SUCCESS");
        intent.putExtra(TransactionResultActivity.EXTRA_TYPE, "BILL");
        intent.putExtra(TransactionResultActivity.EXTRA_AMOUNT, result.amount);
        intent.putExtra(TransactionResultActivity.EXTRA_FEE, 0L);
        intent.putExtra(TransactionResultActivity.EXTRA_REFERENCE, result.transactionId);
        intent.putExtra(TransactionResultActivity.EXTRA_TIME,
                new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", new Locale("vi", "VN")).format(new Date()));
        intent.putExtra(TransactionResultActivity.EXTRA_SENDER_ACCOUNT, result.accountNumber);
        intent.putExtra(TransactionResultActivity.EXTRA_RECIPIENT_NAME, result.description);
        intent.putExtra(TransactionResultActivity.EXTRA_RECIPIENT_ACCOUNT, currentBill.customerCode);
        intent.putExtra(TransactionResultActivity.EXTRA_DESCRIPTION, result.description);
        intent.putExtra(TransactionResultActivity.EXTRA_BALANCE_AFTER, result.availableBalanceAfter);
        startActivity(intent);
        finish();
    }

    private void setText(int viewId, String value) {
        TextView view = findViewById(viewId);
        if (view != null) view.setText(value == null || value.trim().isEmpty() ? "—" : value);
    }

    private void setStatus(String message) {
        if (lookupStatus != null) lookupStatus.setText(message);
    }

    private void updateButtonState() {
        if (payButton == null) return;
        String code = customerCodeInput == null || customerCodeInput.getText() == null
                ? "" : customerCodeInput.getText().toString().trim();
        payButton.setEnabled(!loading && !paying && checkingAccount != null
                && (currentBill != null || code.length() >= 5));
    }

    private String formatDate(Date date) {
        return date == null ? "—"
                : new SimpleDateFormat("dd/MM/yyyy", new Locale("vi", "VN")).format(date);
    }

    private String formatVnd(long amount) {
        return NumberFormat.getNumberInstance(new Locale("vi", "VN")).format(amount) + " đ";
    }

    private String lastFour(String value) {
        if (value == null) return "••••";
        String digits = value.replaceAll("\\s+", "");
        return digits.length() <= 4 ? digits : digits.substring(digits.length() - 4);
    }
}
