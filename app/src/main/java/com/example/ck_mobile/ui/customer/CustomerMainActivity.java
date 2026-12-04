package com.example.ck_mobile.ui.customer;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.example.ck_mobile.R;
import com.example.ck_mobile.model.AccountTransaction;
import com.example.ck_mobile.model.BankAccount;
import com.example.ck_mobile.repository.AccountRepository;
import com.example.ck_mobile.repository.BankDataRepository;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.example.ck_mobile.utils.FinancialCalculator;
import com.example.ck_mobile.utils.SessionManager;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class CustomerMainActivity extends BaseSecureActivity {

    private TextView tvCustomerName;
    private TextView tvTotalBalance;
    private TextView tvKycStatus;
    private TextView tvHomeAccountCount;
    private TextView tvCheckingNumber;
    private TextView tvCheckingBalance;
    private TextView tvSavingRate;
    private TextView tvSavingBalance;
    private TextView tvMortgageBalance;
    private TextView tvMortgageDue;
    private final TextView[][] transactionViews = new TextView[3][4];

    private boolean isBalanceVisible = true;
    private double totalDepositBalance;
    private final List<BankAccount> customerAccounts = new ArrayList<>();
    private AccountRepository accountRepository;
    private BankDataRepository bankDataRepository;

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_CUSTOMER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_home_customer);

        tvCustomerName = findViewById(R.id.tv_customer_name);
        tvTotalBalance = findViewById(R.id.tv_total_balance);
        tvKycStatus = findViewById(R.id.tv_home_kyc_status);
        tvHomeAccountCount = findViewById(R.id.tv_home_account_count);
        tvCheckingNumber = findViewById(R.id.tv_home_checking_number);
        tvCheckingBalance = findViewById(R.id.tv_home_checking_balance);
        tvSavingRate = findViewById(R.id.tv_home_saving_rate);
        tvSavingBalance = findViewById(R.id.tv_home_saving_balance);
        tvMortgageBalance = findViewById(R.id.tv_home_mortgage_balance);
        tvMortgageDue = findViewById(R.id.tv_home_mortgage_due);

        bindTransactionViews();
        accountRepository = new AccountRepository();
        bankDataRepository = new BankDataRepository();
        hideSampleContent();
        bindCustomerActions();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadHomeData();
    }

    private void hideSampleContent() {
        setVisible(R.id.card_acc_checking, false);
        setVisible(R.id.card_acc_saving, false);
        setVisible(R.id.card_acc_mortgage, false);
        for (int i = 1; i <= 3; i++) {
            View row = findViewById(transactionRowId(i));
            if (row != null) row.setVisibility(View.GONE);
        }
        if (tvCustomerName != null) tvCustomerName.setText("Xin chào");
        if (tvTotalBalance != null) tvTotalBalance.setText("Đang tải...");
        if (tvKycStatus != null) tvKycStatus.setText("Đang tải trạng thái eKYC...");
        if (tvHomeAccountCount != null) tvHomeAccountCount.setText("0");
    }

    private void setVisible(int id, boolean visible) {
        View view = findViewById(id);
        if (view != null) view.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private int transactionRowId(int index) {
        if (index == 1) return R.id.tx_item_1;
        if (index == 2) return R.id.tx_item_2;
        return R.id.tx_item_3;
    }

    private void bindTransactionViews() {
        transactionViews[0][0] = findViewById(R.id.tv_home_tx_1_title);
        transactionViews[0][1] = findViewById(R.id.tv_home_tx_1_date);
        transactionViews[0][2] = findViewById(R.id.tv_home_tx_1_amount);
        transactionViews[0][3] = findViewById(R.id.tv_home_tx_1_status);
        transactionViews[1][0] = findViewById(R.id.tv_home_tx_2_title);
        transactionViews[1][1] = findViewById(R.id.tv_home_tx_2_date);
        transactionViews[1][2] = findViewById(R.id.tv_home_tx_2_amount);
        transactionViews[1][3] = findViewById(R.id.tv_home_tx_2_status);
        transactionViews[2][0] = findViewById(R.id.tv_home_tx_3_title);
        transactionViews[2][1] = findViewById(R.id.tv_home_tx_3_date);
        transactionViews[2][2] = findViewById(R.id.tv_home_tx_3_amount);
        transactionViews[2][3] = findViewById(R.id.tv_home_tx_3_status);
    }

    private void loadHomeData() {
        FirebaseUser user = auth.getCurrentUser();
        String uid = user != null ? user.getUid() : SessionManager.getInstance(this).getActiveCustomerUid();
        if (uid == null || uid.trim().isEmpty()) return;

        bankDataRepository.getProfile(uid, new BankDataRepository.ProfileCallback() {
            @Override
            public void onSuccess(DocumentSnapshot profile,
                                  DocumentSnapshot kyc) {
                if (isFinishing() || isDestroyed()) return;
                String name = profile.getString("fullName");
                tvCustomerName.setText(name == null || name.trim().isEmpty()
                        ? "Xin chào" : "Xin chào, " + name.trim());
                if (tvKycStatus != null) {
                    String status = kyc != null && kyc.exists() ? kyc.getString("status")
                            : profile.getString("kycStatus");
                    tvKycStatus.setText(kycLabel(status));
                }
            }

            @Override
            public void onError(String message) {
                if (tvCustomerName != null) tvCustomerName.setText("Xin chào");
                if (tvKycStatus != null) tvKycStatus.setText("Không tải được trạng thái eKYC");
                Toast.makeText(CustomerMainActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });

        accountRepository.getCustomerAccounts(uid, new AccountRepository.AccountsCallback() {
            @Override
            public void onSuccess(List<BankAccount> accounts) {
                if (isFinishing() || isDestroyed()) return;
                customerAccounts.clear();
                if (accounts != null) customerAccounts.addAll(accounts);
                renderAccounts();
            }

            @Override
            public void onError(String message) {
                setVisible(R.id.card_acc_checking, false);
                setVisible(R.id.card_acc_saving, false);
                setVisible(R.id.card_acc_mortgage, false);
                if (tvTotalBalance != null) tvTotalBalance.setText("Không tải được dữ liệu");
                Toast.makeText(CustomerMainActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });

        accountRepository.getRecentTransactions(uid, 3, new AccountRepository.TransactionsCallback() {
            @Override
            public void onSuccess(List<AccountTransaction> transactions) {
                if (!isFinishing() && !isDestroyed()) renderTransactions(transactions);
            }

            @Override
            public void onError(String message) {
                for (int i = 1; i <= 3; i++) setVisible(transactionRowId(i), false);
                Toast.makeText(CustomerMainActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void renderAccounts() {
        BankAccount checking = findAccount(BankAccount.TYPE_CHECKING);
        BankAccount saving = findAccount(BankAccount.TYPE_SAVING);
        BankAccount mortgage = findAccount(BankAccount.TYPE_MORTGAGE);

        totalDepositBalance = (checking != null ? checking.getBalance() : 0)
                + (saving != null ? saving.getBalance() : 0);
        updateBalanceVisibility();

        if (tvHomeAccountCount != null) tvHomeAccountCount.setText(String.valueOf(customerAccounts.size()));

        if (checking != null) {
            setVisible(R.id.card_acc_checking, true);
            if (tvCheckingNumber != null) tvCheckingNumber.setText(formatAccountNumber(checking.getAccountNumber()));
            if (tvCheckingBalance != null) tvCheckingBalance.setText(FinancialCalculator.formatVnd(checking.getBalance()));
            View card = findViewById(R.id.card_acc_checking);
            if (card != null) card.setOnClickListener(v -> openAccountDetail(checking));
        } else setVisible(R.id.card_acc_checking, false);

        if (saving != null) {
            setVisible(R.id.card_acc_saving, true);
            if (tvSavingRate != null) tvSavingRate.setText(String.format(Locale.US, "%.2f%% / năm", saving.getInterestRate()));
            if (tvSavingBalance != null) tvSavingBalance.setText(FinancialCalculator.formatVnd(saving.getBalance()));
            View card = findViewById(R.id.card_acc_saving);
            if (card != null) card.setOnClickListener(v -> openAccountDetail(saving));
        } else setVisible(R.id.card_acc_saving, false);

        if (mortgage != null) {
            setVisible(R.id.card_acc_mortgage, true);
            if (tvMortgageBalance != null) tvMortgageBalance.setText(FinancialCalculator.formatVnd(mortgage.getBalance()));
            if (tvMortgageDue != null) tvMortgageDue.setText(
                    mortgage.getNextDueDate() == null || mortgage.getNextDueDate().trim().isEmpty()
                            ? "Chưa có lịch trả nợ" : mortgage.getNextDueDate());
            View card = findViewById(R.id.card_acc_mortgage);
            if (card != null) card.setOnClickListener(v -> openMortgageAccount());
        } else setVisible(R.id.card_acc_mortgage, false);
    }

    private BankAccount findAccount(String type) {
        for (BankAccount account : customerAccounts) {
            if (type.equalsIgnoreCase(account.getAccountType())) return account;
        }
        return null;
    }

    private void updateBalanceVisibility() {
        if (tvTotalBalance != null) {
            tvTotalBalance.setText(isBalanceVisible
                    ? FinancialCalculator.formatVnd(totalDepositBalance) : "••••••••");
        }
        if (tvCheckingBalance != null) {
            BankAccount checking = findAccount(BankAccount.TYPE_CHECKING);
            tvCheckingBalance.setText(checking == null ? "—" : isBalanceVisible
                    ? FinancialCalculator.formatVnd(checking.getBalance()) : "••••••••");
        }
        if (tvSavingBalance != null) {
            BankAccount saving = findAccount(BankAccount.TYPE_SAVING);
            tvSavingBalance.setText(saving == null ? "—" : isBalanceVisible
                    ? FinancialCalculator.formatVnd(saving.getBalance()) : "••••••••");
        }
        if (tvMortgageBalance != null) {
            BankAccount mortgage = findAccount(BankAccount.TYPE_MORTGAGE);
            tvMortgageBalance.setText(mortgage == null ? "—" : isBalanceVisible
                    ? FinancialCalculator.formatVnd(mortgage.getBalance()) : "••••••••");
        }
    }

    private void renderTransactions(List<AccountTransaction> transactions) {
        for (int i = 0; i < 3; i++) {
            View row = findViewById(transactionRowId(i + 1));
            if (i >= transactions.size()) {
                if (row != null) row.setVisibility(View.GONE);
                continue;
            }
            AccountTransaction transaction = transactions.get(i);
            if (row != null) row.setVisibility(View.VISIBLE);
            setTransactionText(i, 0, transaction.getTitle());
            setTransactionText(i, 1, transaction.getCategory() + " • " + transaction.getDateTimeLabel());
            String amount = (transaction.getAmount() >= 0 ? "+" : "−")
                    + FinancialCalculator.formatVnd(Math.abs(transaction.getAmount()));
            setTransactionText(i, 2, amount);
            setTransactionText(i, 3, statusLabel(transaction.getStatus()));
        }
    }

    private void setTransactionText(int row, int column, String value) {
        TextView view = transactionViews[row][column];
        if (view != null) view.setText(value == null ? "" : value);
    }

    private String kycLabel(String status) {
        if ("APPROVED".equalsIgnoreCase(status)) return "Đã xác thực eKYC";
        if ("PENDING".equalsIgnoreCase(status)) return "eKYC đang chờ duyệt";
        if ("REJECTED".equalsIgnoreCase(status)) return "eKYC chưa được chấp thuận";
        return "Chưa xác thực eKYC";
    }

    private String statusLabel(String status) {
        if ("SUCCESS".equalsIgnoreCase(status)) return "Thành công";
        if ("PENDING".equalsIgnoreCase(status)) return "Đang xử lý";
        if ("FAILED".equalsIgnoreCase(status)) return "Thất bại";
        return status == null ? "Không rõ" : status;
    }

    private String formatAccountNumber(String accountNumber) {
        if (accountNumber == null) return "Chưa có số tài khoản";
        String clean = accountNumber.replace(" ", "");
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < clean.length(); i++) {
            if (i > 0 && i % 4 == 0) result.append(' ');
            result.append(clean.charAt(i));
        }
        return result.toString();
    }

    private void openAccountDetail(BankAccount account) {
        Class<?> destination = BankAccount.TYPE_CHECKING.equalsIgnoreCase(account.getAccountType())
                ? CheckingDetailActivity.class : SavingDetailActivity.class;
        Intent intent = new Intent(this, destination);
        intent.putExtra(CustomerAccountsActivity.EXTRA_ACCOUNT_ID, account.getAccountId());
        intent.putExtra(CustomerAccountsActivity.EXTRA_ACCOUNT_DATA, account);
        startActivity(intent);
    }

    private void openMortgageAccount() {
        BankAccount mortgage = findAccount(BankAccount.TYPE_MORTGAGE);
        BankAccount checking = findAccount(BankAccount.TYPE_CHECKING);
        if (mortgage == null) {
            Toast.makeText(this, "Bạn chưa có khoản vay thế chấp.", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(this, MortgageDetailActivity.class);
        intent.putExtra(CustomerAccountsActivity.EXTRA_ACCOUNT_ID, mortgage.getAccountId());
        intent.putExtra(CustomerAccountsActivity.EXTRA_ACCOUNT_DATA, mortgage);
        if (checking != null) intent.putExtra(CustomerAccountsActivity.EXTRA_CHECKING_ACCOUNT, checking);
        startActivity(intent);
    }


    private void showCashTransactionPicker() {
        new AlertDialog.Builder(this)
                .setTitle("Nạp / Rút tiền")
                .setItems(new String[]{"Nạp tiền", "Rút tiền"}, (dialog, which) -> {
                    String type = which == 0 ? "DEPOSIT" : "WITHDRAW";
                    Intent intent = new Intent(this, CashTransactionActivity.class);
                    intent.putExtra(CashTransactionActivity.EXTRA_TYPE, type);
                    startActivity(intent);
                })
                .setNegativeButton("Đóng", null)
                .show();
    }

    private void showTransferPicker() {
        new AlertDialog.Builder(this)
                .setTitle("Chuyển khoản")
                .setItems(new String[]{
                        "Chuyển khoản nội bộ TDT Bank",
                        "Chuyển liên ngân hàng (mô phỏng)"
                }, (dialog, which) -> {
                    if (which == 0) {
                        startActivity(new Intent(this, InternalTransferActivity.class));
                    } else if (which == 1) {
                        startActivity(new Intent(this, InterbankTransferActivity.class));
                    }
                })
                .setNegativeButton("Đóng", null)
                .show();
    }

    private void openUtilitiesHub() {
        startActivity(new Intent(this, CustomerUtilitiesActivity.class));
    }

    private void openBillUtility(String serviceId) {
        Intent intent = new Intent(this, UtilityBillPaymentActivity.class);
        intent.putExtra(UtilityBillPaymentActivity.EXTRA_SERVICE_ID, serviceId);
        startActivity(intent);
    }

    private void openServiceUtility(String category) {
        Intent intent = new Intent(this, UtilityServiceActivity.class);
        intent.putExtra(UtilityServiceActivity.EXTRA_CATEGORY, category);
        startActivity(intent);
    }

    private void openBranches() {
        startActivity(new Intent(this, CustomerBranchMapActivity.class));
    }

    private void bindCustomerActions() {
        CustomerNavigation.bind(this);

        View kycBadge = findViewById(R.id.badge_ekyc_status);
        if (kycBadge != null) {
            kycBadge.setClickable(true);
            kycBadge.setFocusable(true);
            kycBadge.setContentDescription("Mở quy trình xác thực khuôn mặt");
            kycBadge.setOnClickListener(v ->
                    startActivity(new Intent(this, CustomerFaceKycActivity.class)));
        }

        View btnToggleBalance = findViewById(R.id.btn_toggle_balance);
        if (btnToggleBalance != null) btnToggleBalance.setOnClickListener(v -> {
            isBalanceVisible = !isBalanceVisible;
            updateBalanceVisibility();
        });

        View btnManageAccounts = findViewById(R.id.btn_manage_accounts);
        View btnAllAccounts = findViewById(R.id.btn_all_accounts);
        View.OnClickListener openAccounts = v ->
                startActivity(new Intent(this, CustomerAccountsActivity.class));
        if (btnManageAccounts != null) btnManageAccounts.setOnClickListener(openAccounts);
        if (btnAllAccounts != null) btnAllAccounts.setOnClickListener(openAccounts);

        View avatar = findViewById(R.id.card_top_avatar);
        if (avatar != null) avatar.setOnClickListener(v ->
                startActivity(new Intent(this, CustomerProfileActivity.class)));

        View btnAllTransactions = findViewById(R.id.btn_all_transactions);
        if (btnAllTransactions != null) {
            btnAllTransactions.setOnClickListener(v ->
                    startActivity(new Intent(this, TransactionHistoryActivity.class)));
        }

        View cashAction = findViewById(R.id.btn_quick_deposit_withdraw);
        if (cashAction != null) cashAction.setOnClickListener(v -> showCashTransactionPicker());

        View transferAction = findViewById(R.id.btn_quick_transfer);
        if (transferAction != null) transferAction.setOnClickListener(v -> showTransferPicker());

        View payBill = findViewById(R.id.btn_quick_pay_bill);
        if (payBill != null) payBill.setOnClickListener(v -> openUtilitiesHub());

        View electricity = findViewById(R.id.util_electricity);
        if (electricity != null) electricity.setOnClickListener(v -> openBillUtility("ELEC_EVNHCMC"));

        View water = findViewById(R.id.util_water);
        if (water != null) water.setOnClickListener(v -> openBillUtility("WATER_SAWACO"));

        View phoneTopUp = findViewById(R.id.util_topup_phone);
        if (phoneTopUp != null) phoneTopUp.setOnClickListener(v -> openServiceUtility("TOPUP"));

        View movie = findViewById(R.id.util_movie_ticket);
        if (movie != null) movie.setOnClickListener(v -> openServiceUtility("MOVIE"));

        View flight = findViewById(R.id.util_flight);
        if (flight != null) flight.setOnClickListener(v -> openServiceUtility("FLIGHT"));

        View hotel = findViewById(R.id.util_hotel);
        if (hotel != null) hotel.setOnClickListener(v -> openServiceUtility("HOTEL"));

        View shopping = findViewById(R.id.util_shopping);
        if (shopping != null) shopping.setOnClickListener(v -> openServiceUtility("SHOP"));

        View branches = findViewById(R.id.util_branches);
        if (branches != null) branches.setOnClickListener(v -> openBranches());

        View btnChatbot = findViewById(R.id.btn_chatbot_fab);
        if (btnChatbot != null) {
            btnChatbot.setOnClickListener(v ->
                    startActivity(new Intent(this, AiChatbotActivity.class)));
        }

        int[] developingIds = {
                R.id.btn_top_notifications, R.id.btn_hero_search,
                R.id.btn_quick_scan_qr
        };
        View.OnClickListener devListener = v -> AuthSessionHelper.showDevelopingToast(this);
        for (int id : developingIds) {
            View target = findViewById(id);
            if (target != null) target.setOnClickListener(devListener);
        }
    }
}
