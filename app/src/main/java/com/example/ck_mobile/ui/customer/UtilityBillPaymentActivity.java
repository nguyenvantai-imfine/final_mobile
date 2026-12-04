package com.example.ck_mobile.ui.customer;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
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
import com.google.android.material.card.MaterialCardView;
import com.google.firebase.auth.FirebaseUser;

import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * T38: displays the signed-in customer's existing unpaid demo bills from Firestore.
 * Payment continues through the shared demo OTP screen before the atomic Firestore debit.
 */
public class UtilityBillPaymentActivity extends BaseSecureActivity {
    public static final String EXTRA_SERVICE_ID = "utility_bill_service_id";

    private String serviceId;
    private String uid;
    private AccountRepository accountRepository;
    private UtilityBillRepository billRepository;
    private BankAccount checkingAccount;

    private TextView titleView;
    private TextView accountView;
    private TextView balanceView;
    private TextView statusView;
    private TextView countView;
    private TextView emptyView;
    private LinearLayout billList;
    private final List<UtilityBillRepository.BillRecord> currentBills = new ArrayList<>();

    private boolean loadingBills;
    private boolean hasLoadedBills;

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_CUSTOMER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        serviceId = getIntent().getStringExtra(EXTRA_SERVICE_ID);
        if (!isSupportedService(serviceId)) {
            Toast.makeText(this, "Loại hóa đơn không hợp lệ.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        setContentView(R.layout.activity_utility_bill_payment);
        titleView = findViewById(R.id.tv_bill_screen_title);
        accountView = findViewById(R.id.tv_bill_source_account);
        balanceView = findViewById(R.id.tv_bill_available_balance);
        statusView = findViewById(R.id.tv_bill_lookup_status);
        countView = findViewById(R.id.tv_bill_count);
        emptyView = findViewById(R.id.tv_bill_empty);
        billList = findViewById(R.id.layout_bill_list);

        if (titleView != null) titleView.setText(serviceTitle(serviceId));
        View back = findViewById(R.id.btn_back);
        if (back != null) back.setOnClickListener(v -> finish());

        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            finish();
            return;
        }

        uid = user.getUid();
        accountRepository = new AccountRepository();
        billRepository = new UtilityBillRepository();

        loadCheckingAccount();
        loadBills();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Refresh after returning from OTP/result so a paid bill disappears from the list.
        if (hasLoadedBills && !loadingBills) {
            loadCheckingAccount();
            loadBills();
        }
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
                    if (accountView != null) accountView.setText("Không tìm thấy tài khoản Checking ACTIVE");
                    if (balanceView != null) balanceView.setText("—");
                    Toast.makeText(UtilityBillPaymentActivity.this,
                            "Bạn cần tài khoản Checking ACTIVE để thanh toán.", Toast.LENGTH_LONG).show();
                } else {
                    bindCheckingAccount();
                    renderBills(currentBills);
                }
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                if (accountView != null) accountView.setText("Không tải được tài khoản");
                if (balanceView != null) balanceView.setText("—");
                Toast.makeText(UtilityBillPaymentActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void bindCheckingAccount() {
        if (checkingAccount == null) return;
        if (accountView != null) {
            accountView.setText("Checking •••• " + lastFour(checkingAccount.getAccountNumber()));
        }
        if (balanceView != null) {
            balanceView.setText(formatVnd((long) checkingAccount.getBalance()));
        }
    }

    private void loadBills() {
        if (loadingBills || billRepository == null) return;
        loadingBills = true;
        setStatus("Đang tải hóa đơn của bạn từ Firestore...");
        if (emptyView != null) emptyView.setVisibility(View.GONE);

        billRepository.findUnpaidBills(uid, serviceId, new UtilityBillRepository.BillsCallback() {
            @Override
            public void onSuccess(List<UtilityBillRepository.BillRecord> bills) {
                if (isFinishing() || isDestroyed()) return;
                loadingBills = false;
                hasLoadedBills = true;
                currentBills.clear();
                if (bills != null) currentBills.addAll(bills);
                renderBills(currentBills);
                setStatus(currentBills.isEmpty()
                        ? "Không tìm thấy hóa đơn chưa thanh toán trong tài khoản Firestore này."
                        : "Đã tải hóa đơn trực tiếp từ Firestore.");
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                loadingBills = false;
                hasLoadedBills = true;
                currentBills.clear();
                renderBills(currentBills);
                setStatus("Không tải được hóa đơn: " + message);
            }
        });
    }

    private void renderBills(List<UtilityBillRepository.BillRecord> bills) {
        if (billList == null) return;
        billList.removeAllViews();

        int count = bills == null ? 0 : bills.size();
        if (countView != null) countView.setText("Hóa đơn chờ thanh toán (" + count + ")");
        if (emptyView != null) emptyView.setVisibility(count == 0 ? View.VISIBLE : View.GONE);

        if (bills == null) return;
        for (UtilityBillRepository.BillRecord bill : bills) {
            billList.addView(createBillCard(bill));
        }
    }

    private View createBillCard(UtilityBillRepository.BillRecord bill) {
        MaterialCardView card = new MaterialCardView(this);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cardParams.bottomMargin = dp(12);
        card.setLayoutParams(cardParams);
        card.setRadius(dp(14));
        card.setCardElevation(dp(1));
        card.setStrokeWidth(dp(1));
        card.setStrokeColor(Color.parseColor("#EAE5EB"));
        card.setCardBackgroundColor(Color.WHITE);
        card.setUseCompatPadding(true);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.addView(content);

        TextView title = text(bill.itemTitle, 16, "#25212A", true);
        content.addView(title);

        TextView provider = text(bill.providerName, 13, "#68616B", false);
        addTop(content, provider, 4);

        String periodAndCode = "Kỳ " + safe(bill.period, "—")
                + "  •  Mã KH: " + safe(bill.customerCode, "—");
        addTop(content, text(periodAndCode, 12, "#68616B", false), 8);

        if (!isBlank(bill.customerName)) {
            addTop(content, text("Khách hàng: " + bill.customerName, 13, "#3D3740", false), 4);
        }
        String detail = !isBlank(bill.address) ? bill.address : bill.meterCode;
        if (!isBlank(detail)) addTop(content, text(detail, 12, "#68616B", false), 4);
        addTop(content, text("Hạn thanh toán: " + formatDate(bill.dueDate), 12, "#68616B", false), 4);

        LinearLayout bottomRow = new LinearLayout(this);
        bottomRow.setGravity(Gravity.CENTER_VERTICAL);
        bottomRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams bottomParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bottomParams.topMargin = dp(14);
        content.addView(bottomRow, bottomParams);

        TextView amount = text(formatVnd(bill.total), 18, "#A50064", true);
        amount.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        bottomRow.addView(amount);

        MaterialButton pay = new MaterialButton(this);
        pay.setText("Thanh toán");
        pay.setTextColor(Color.WHITE);
        pay.setTextSize(13);
        pay.setCornerRadius(dp(9));
        pay.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#A50064")));
        pay.setMinHeight(dp(42));
        pay.setInsetTop(0);
        pay.setInsetBottom(0);
        pay.setEnabled(checkingAccount != null);
        pay.setOnClickListener(v -> confirmBillPayment(bill));
        bottomRow.addView(pay);

        return card;
    }

    private void confirmBillPayment(UtilityBillRepository.BillRecord bill) {
        if (checkingAccount == null || bill == null) {
            Toast.makeText(this, "Chưa sẵn sàng tài khoản thanh toán.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (bill.total > (long) checkingAccount.getBalance()) {
            new AlertDialog.Builder(this)
                    .setTitle("Số dư không đủ")
                    .setMessage("Số dư khả dụng của tài khoản Checking không đủ để thanh toán hóa đơn này.")
                    .setPositiveButton("Đã hiểu", null)
                    .show();
            return;
        }

        String summary = "Nhà cung cấp: " + bill.providerName
                + "\nKỳ hóa đơn: " + safe(bill.period, "—")
                + "\nMã khách hàng: " + safe(bill.customerCode, "—")
                + "\nSố tiền: " + formatVnd(bill.total)
                + "\nNguồn tiền: Checking •••• " + lastFour(checkingAccount.getAccountNumber())
                + "\n\nSau khi xác nhận, bạn cần nhập OTP demo để hoàn tất thanh toán.";
        new AlertDialog.Builder(this)
                .setTitle("Xác nhận thanh toán")
                .setMessage(summary)
                .setNegativeButton("Để sau", null)
                .setPositiveButton("Tiếp tục nhập OTP", (dialog, which) -> openOtp(bill))
                .show();
    }

    private void openOtp(UtilityBillRepository.BillRecord bill) {
        Intent intent = new Intent(this, CashTransactionOtpActivity.class);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_ACCOUNT_ID, checkingAccount.getAccountId());
        intent.putExtra(CashTransactionOtpActivity.EXTRA_ACCOUNT_NUMBER, checkingAccount.getAccountNumber());
        intent.putExtra(CashTransactionOtpActivity.EXTRA_TYPE, "BILL");
        intent.putExtra(CashTransactionOtpActivity.EXTRA_AMOUNT, bill.total);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_DESCRIPTION,
                safe(bill.itemTitle, "Hóa đơn tiện ích") + " • " + safe(bill.period, ""));
        intent.putExtra(CashTransactionOtpActivity.EXTRA_BILL_ORDER_ID, bill.orderId);
        startActivity(intent);
    }

    private TextView text(String value, float sizeSp, String color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value == null ? "" : value);
        view.setTextSize(sizeSp);
        view.setTextColor(Color.parseColor(color));
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private void addTop(LinearLayout parent, View child, int marginDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(marginDp);
        parent.addView(child, params);
    }

    private void setStatus(String message) {
        if (statusView != null) statusView.setText(message == null ? "" : message);
    }

    private boolean isSupportedService(String value) {
        return "ELEC_EVNHCMC".equals(value)
                || "WATER_SAWACO".equals(value)
                || "BILL_INTERNET".equals(value)
                || "BILL_TUITION".equals(value)
                || "BILL_TV".equals(value);
    }

    private String serviceTitle(String value) {
        if ("ELEC_EVNHCMC".equals(value)) return "Hóa đơn tiền điện";
        if ("WATER_SAWACO".equals(value)) return "Hóa đơn tiền nước";
        if ("BILL_INTERNET".equals(value)) return "Hóa đơn Internet";
        if ("BILL_TUITION".equals(value)) return "Học phí";
        if ("BILL_TV".equals(value)) return "Hóa đơn truyền hình";
        return "Hóa đơn tiện ích";
    }

    private String safe(String value, String fallback) {
        return isBlank(value) ? fallback : value.trim();
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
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

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
