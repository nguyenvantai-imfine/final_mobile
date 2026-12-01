package com.example.ck_mobile.ui.customer;

import android.app.AlertDialog;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.graphics.Typeface;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.ck_mobile.R;
import com.example.ck_mobile.model.AccountTransaction;
import com.example.ck_mobile.model.BankAccount;
import com.example.ck_mobile.repository.AccountRepository;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.example.ck_mobile.utils.FinancialCalculator;
import com.google.firebase.auth.FirebaseUser;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class TransactionHistoryActivity extends BaseSecureActivity {

    private static final int ALL_MONTHS = -1;

    private final List<AccountTransaction> allTransactions = new ArrayList<>();
    private final List<BankAccount> customerAccounts = new ArrayList<>();
    private final Set<Integer> availableMonthKeys = new HashSet<>();

    private AccountRepository accountRepository;
    private LinearLayout transactionListContainer;
    private LinearLayout filterContainer;
    private TextView tvSelectedAccount;
    private TextView tvSelectedMonth;
    private TextView tvTotalIncome;
    private TextView tvIncomeCount;
    private TextView tvTotalExpense;
    private TextView tvExpenseCount;
    private TextView tvHistoryCount;
    private TextView tvHistoryState;
    private EditText etSearch;
    private View searchBox;
    private View retryButton;

    private String selectedAccountId;
    private int selectedMonthKey = ALL_MONTHS;
    private String activeFilter = "ALL";
    private boolean transactionsLoaded;

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_CUSTOMER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_transaction_history);

        accountRepository = new AccountRepository();
        bindViews();
        bindActions();
        renderFilterChips();
        CustomerNavigation.bind(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadHistory();
    }

    private void bindViews() {
        tvSelectedAccount = findViewById(R.id.tv_selected_tx_account);
        tvSelectedMonth = findViewById(R.id.tv_selected_tx_month);
        tvTotalIncome = findViewById(R.id.tv_tx_total_income);
        tvIncomeCount = findViewById(R.id.tv_tx_income_count);
        tvTotalExpense = findViewById(R.id.tv_tx_total_expense);
        tvExpenseCount = findViewById(R.id.tv_tx_expense_count);
        tvHistoryCount = findViewById(R.id.tv_tx_history_count);
        tvHistoryState = findViewById(R.id.tv_tx_history_state);
        transactionListContainer = findViewById(R.id.transaction_list_container);
        filterContainer = findViewById(R.id.tx_filter_container);
        searchBox = findViewById(R.id.search_box);
        etSearch = findViewById(R.id.et_search);
        retryButton = findViewById(R.id.btn_retry_tx_history);
    }

    private void bindActions() {
        View back = findViewById(R.id.btn_back);
        if (back != null) back.setOnClickListener(v -> finish());

        View filterSearch = findViewById(R.id.btn_filter);
        if (filterSearch != null) {
            filterSearch.setOnClickListener(v -> {
                if (searchBox != null) {
                    searchBox.setVisibility(searchBox.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
                    if (searchBox.getVisibility() == View.VISIBLE && etSearch != null) etSearch.requestFocus();
                }
            });
        }

        View closeSearch = findViewById(R.id.btn_close_search);
        if (closeSearch != null) {
            closeSearch.setOnClickListener(v -> {
                if (etSearch != null) etSearch.setText("");
                if (searchBox != null) searchBox.setVisibility(View.GONE);
                applyFilters();
            });
        }

        View accountSelector = findViewById(R.id.account_selector);
        if (accountSelector != null) accountSelector.setOnClickListener(v -> showAccountPicker());

        View monthSelector = findViewById(R.id.month_selector);
        if (monthSelector != null) monthSelector.setOnClickListener(v -> showMonthPicker());

        if (retryButton != null) retryButton.setOnClickListener(v -> loadHistory());

        if (etSearch != null) {
            etSearch.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    applyFilters();
                }
                @Override public void afterTextChanged(Editable s) { }
            });
        }
    }

    private void loadHistory() {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            showLoadError("Phiên đăng nhập không còn hợp lệ. Vui lòng đăng nhập lại.");
            return;
        }

        String uid = user.getUid();
        transactionsLoaded = false;
        allTransactions.clear();
        transactionListContainer.removeAllViews();
        tvHistoryState.setText("Đang tải lịch sử giao dịch...");
        tvHistoryState.setVisibility(View.VISIBLE);
        retryButton.setVisibility(View.GONE);
        tvHistoryCount.setText("Lịch sử giao dịch");

        // Load the current customer's own account list for the account selector.
        accountRepository.getCustomerAccounts(uid, new AccountRepository.AccountsCallback() {
            @Override
            public void onSuccess(List<BankAccount> accounts) {
                if (isFinishing() || isDestroyed()) return;
                customerAccounts.clear();
                if (accounts != null) customerAccounts.addAll(accounts);
                if (selectedAccountId != null && findAccount(selectedAccountId) == null) {
                    selectedAccountId = null;
                }
                updateSelectedAccountLabel();
                if (transactionsLoaded) applyFilters();
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                customerAccounts.clear();
                selectedAccountId = null;
                updateSelectedAccountLabel();
                Toast.makeText(TransactionHistoryActivity.this,
                        "Không tải được danh sách tài khoản: " + message, Toast.LENGTH_LONG).show();
            }
        });

        // The repository query is constrained by ownerUid == the authenticated UID.
        // It sorts locally, avoiding a composite-index dependency for this read-only history.
        accountRepository.getRecentTransactions(uid, Integer.MAX_VALUE,
                new AccountRepository.TransactionsCallback() {
                    @Override
                    public void onSuccess(List<AccountTransaction> transactions) {
                        if (isFinishing() || isDestroyed()) return;
                        allTransactions.clear();
                        if (transactions != null) allTransactions.addAll(transactions);
                        transactionsLoaded = true;
                        retryButton.setVisibility(View.GONE);
                        rebuildAvailableMonths();
                        updateSelectedMonthLabel();
                        applyFilters();
                    }

                    @Override
                    public void onError(String message) {
                        if (isFinishing() || isDestroyed()) return;
                        transactionsLoaded = false;
                        showLoadError(message);
                    }
                });
    }

    private void showLoadError(String message) {
        tvHistoryState.setText("Không thể tải lịch sử giao dịch. " + message);
        tvHistoryState.setVisibility(View.VISIBLE);
        retryButton.setVisibility(View.VISIBLE);
        transactionListContainer.removeAllViews();
        tvHistoryCount.setText("Lịch sử giao dịch");
        updateSummary(new ArrayList<>());
    }

    private void rebuildAvailableMonths() {
        availableMonthKeys.clear();
        for (AccountTransaction transaction : allTransactions) {
            if (transaction.getTimestamp() <= 0) continue;
            Calendar calendar = Calendar.getInstance();
            calendar.setTimeInMillis(transaction.getTimestamp());
            availableMonthKeys.add(monthKey(calendar));
        }
        if (selectedMonthKey != ALL_MONTHS && !availableMonthKeys.contains(selectedMonthKey)) {
            selectedMonthKey = ALL_MONTHS;
        }
    }

    private void updateSelectedAccountLabel() {
        if (selectedAccountId == null) {
            tvSelectedAccount.setText("Tất cả tài khoản của tôi");
            return;
        }
        BankAccount account = findAccount(selectedAccountId);
        tvSelectedAccount.setText(account == null ? "Tất cả tài khoản của tôi" : accountLabel(account));
    }

    private void updateSelectedMonthLabel() {
        if (selectedMonthKey == ALL_MONTHS) {
            tvSelectedMonth.setText("Toàn bộ thời gian");
            return;
        }
        int month = selectedMonthKey % 100;
        int year = selectedMonthKey / 100;
        tvSelectedMonth.setText(String.format(Locale.getDefault(), "Tháng %02d/%04d", month, year));
    }

    private void showAccountPicker() {
        List<String> labels = new ArrayList<>();
        labels.add("Tất cả tài khoản của tôi");
        int checkedIndex = 0;
        for (int i = 0; i < customerAccounts.size(); i++) {
            BankAccount account = customerAccounts.get(i);
            labels.add(accountLabel(account));
            if (account.getAccountId() != null && account.getAccountId().equals(selectedAccountId)) {
                checkedIndex = i + 1;
            }
        }

        new AlertDialog.Builder(this)
                .setTitle("Chọn tài khoản")
                .setSingleChoiceItems(labels.toArray(new String[0]), checkedIndex, (dialog, which) -> {
                    selectedAccountId = which == 0 ? null : customerAccounts.get(which - 1).getAccountId();
                    updateSelectedAccountLabel();
                    dialog.dismiss();
                    applyFilters();
                })
                .setNegativeButton("Đóng", null)
                .show();
    }

    private void showMonthPicker() {
        List<Integer> monthKeys = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        monthKeys.add(ALL_MONTHS);
        labels.add("Toàn bộ thời gian");

        Set<Integer> added = new HashSet<>();
        for (AccountTransaction transaction : allTransactions) {
            if (transaction.getTimestamp() <= 0) continue;
            Calendar calendar = Calendar.getInstance();
            calendar.setTimeInMillis(transaction.getTimestamp());
            int key = monthKey(calendar);
            if (added.add(key)) {
                monthKeys.add(key);
                labels.add(String.format(Locale.getDefault(), "Tháng %02d/%04d",
                        calendar.get(Calendar.MONTH) + 1, calendar.get(Calendar.YEAR)));
            }
        }

        int checkedIndex = monthKeys.indexOf(selectedMonthKey);
        if (checkedIndex < 0) checkedIndex = 0;
        new AlertDialog.Builder(this)
                .setTitle("Lọc theo tháng")
                .setSingleChoiceItems(labels.toArray(new String[0]), checkedIndex, (dialog, which) -> {
                    selectedMonthKey = monthKeys.get(which);
                    updateSelectedMonthLabel();
                    dialog.dismiss();
                    applyFilters();
                })
                .setNegativeButton("Đóng", null)
                .show();
    }

    private int monthKey(Calendar calendar) {
        return calendar.get(Calendar.YEAR) * 100 + calendar.get(Calendar.MONTH) + 1;
    }

    private BankAccount findAccount(String accountId) {
        for (BankAccount account : customerAccounts) {
            if (accountId != null && accountId.equals(account.getAccountId())) return account;
        }
        return null;
    }

    private String accountLabel(BankAccount account) {
        String title = account.getTitle() == null ? "Tài khoản" : account.getTitle();
        String number = maskAccountNumber(account.getAccountNumber());
        return number.isEmpty() ? title : title + " • " + number;
    }

    private String maskAccountNumber(String accountNumber) {
        if (accountNumber == null || accountNumber.trim().isEmpty()) return "";
        String digits = accountNumber.replaceAll("\\s+", "");
        return digits.length() <= 4 ? digits : "•••• " + digits.substring(digits.length() - 4);
    }

    private void renderFilterChips() {
        if (filterContainer == null) return;
        filterContainer.removeAllViews();
        String[][] options = {
                {"ALL", "Tất cả"},
                {"IN", "Tiền vào"},
                {"TRANSFER", "Chuyển tiền"},
                {"BILL", "Hóa đơn"},
                {"TOPUP", "Nạp tiền"},
                {"UTILITY", "Tiện ích"}
        };

        for (String[] option : options) {
            TextView chip = new TextView(this);
            chip.setText(option[1]);
            chip.setTextSize(13);
            chip.setGravity(Gravity.CENTER);
            chip.setSingleLine(true);
            chip.setPadding(dp(14), dp(7), dp(14), dp(7));
            chip.setTypeface(null, activeFilter.equals(option[0]) ? Typeface.BOLD : Typeface.NORMAL);
            boolean active = activeFilter.equals(option[0]);
            chip.setBackgroundResource(active ? R.drawable.bg_filter_active : R.drawable.bg_filter_inactive);
            chip.setTextColor(ContextCompat.getColor(this,
                    active ? R.color.tdt_on_primary : R.color.tdt_text_secondary));
            chip.setOnClickListener(v -> {
                activeFilter = option[0];
                renderFilterChips();
                applyFilters();
            });

            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.setMargins(0, 0, dp(8), 0);
            filterContainer.addView(chip, params);
        }
    }

    private void applyFilters() {
        if (!transactionsLoaded) return;

        String keyword = etSearch != null && etSearch.getText() != null
                ? etSearch.getText().toString().trim().toLowerCase(Locale.ROOT) : "";
        List<AccountTransaction> summaryTransactions = new ArrayList<>();
        List<AccountTransaction> filtered = new ArrayList<>();

        for (AccountTransaction transaction : allTransactions) {
            boolean matchesAccount = selectedAccountId == null
                    || selectedAccountId.equals(transaction.getAccountId());
            boolean matchesMonth = matchesSelectedMonth(transaction);
            if (!matchesAccount || !matchesMonth) continue;

            summaryTransactions.add(transaction);

            boolean matchesCategory = matchesActiveFilter(transaction);
            boolean matchesSearch = keyword.isEmpty() || matchesKeyword(transaction, keyword);
            if (matchesCategory && matchesSearch) filtered.add(transaction);
        }

        updateSummary(summaryTransactions);
        renderTransactions(filtered);
        tvHistoryCount.setText("Lịch sử giao dịch (" + filtered.size() + ")");
    }

    private boolean matchesSelectedMonth(AccountTransaction transaction) {
        if (selectedMonthKey == ALL_MONTHS) return true;
        if (transaction.getTimestamp() <= 0) return false;
        Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(transaction.getTimestamp());
        return monthKey(calendar) == selectedMonthKey;
    }

    private boolean matchesActiveFilter(AccountTransaction transaction) {
        String category = transaction.getCategory() == null
                ? "" : transaction.getCategory().toUpperCase(Locale.ROOT);
        switch (activeFilter) {
            case "IN":
                return transaction.getAmount() > 0;
            case "TRANSFER":
                return category.contains("TRANSFER");
            case "BILL":
                return category.contains("BILL") || category.contains("PAYMENT");
            case "TOPUP":
                return category.contains("TOPUP");
            case "UTILITY":
                return category.equals("FLIGHT") || category.equals("HOTEL")
                        || category.equals("MOVIE") || category.equals("SHOP")
                        || category.equals("GIFT") || category.equals("INSURANCE");
            default:
                return true;
        }
    }

    private boolean matchesKeyword(AccountTransaction transaction, String keyword) {
        String title = transaction.getTitle() == null ? "" : transaction.getTitle().toLowerCase(Locale.ROOT);
        String date = transaction.getDateTimeLabel() == null ? "" : transaction.getDateTimeLabel().toLowerCase(Locale.ROOT);
        String id = transaction.getTransactionId() == null ? "" : transaction.getTransactionId().toLowerCase(Locale.ROOT);
        String accountId = transaction.getAccountId() == null ? "" : transaction.getAccountId().toLowerCase(Locale.ROOT);
        String amount = FinancialCalculator.formatVnd(Math.abs(transaction.getAmount())).toLowerCase(Locale.ROOT);
        BankAccount account = findAccount(transaction.getAccountId());
        String accountNumber = account == null || account.getAccountNumber() == null
                ? "" : account.getAccountNumber().toLowerCase(Locale.ROOT);
        return title.contains(keyword) || date.contains(keyword) || id.contains(keyword)
                || accountId.contains(keyword) || accountNumber.contains(keyword) || amount.contains(keyword);
    }

    private void updateSummary(List<AccountTransaction> transactions) {
        double income = 0;
        double expense = 0;
        int incomeCount = 0;
        int expenseCount = 0;

        for (AccountTransaction transaction : transactions) {
            if (!isSuccessful(transaction)) continue;
            if (transaction.getAmount() > 0) {
                income += transaction.getAmount();
                incomeCount++;
            } else if (transaction.getAmount() < 0) {
                expense += Math.abs(transaction.getAmount());
                expenseCount++;
            }
        }

        tvTotalIncome.setText("+" + FinancialCalculator.formatVnd(income));
        tvIncomeCount.setText(incomeCount + " giao dịch thành công");
        tvTotalExpense.setText("-" + FinancialCalculator.formatVnd(expense));
        tvExpenseCount.setText(expenseCount + " giao dịch thành công");
    }

    private boolean isSuccessful(AccountTransaction transaction) {
        String status = transaction.getStatus();
        return status != null && ("SUCCESS".equalsIgnoreCase(status)
                || "COMPLETED".equalsIgnoreCase(status));
    }

    private void renderTransactions(List<AccountTransaction> transactions) {
        transactionListContainer.removeAllViews();
        if (transactions.isEmpty()) {
            tvHistoryState.setText(allTransactions.isEmpty()
                    ? "Chưa có giao dịch được ghi nhận cho tài khoản này."
                    : "Không tìm thấy giao dịch phù hợp với bộ lọc.");
            tvHistoryState.setVisibility(View.VISIBLE);
            return;
        }

        tvHistoryState.setVisibility(View.GONE);
        String previousGroup = null;
        LayoutInflater inflater = LayoutInflater.from(this);

        for (AccountTransaction transaction : transactions) {
            String group = groupLabel(transaction);
            if (!group.equals(previousGroup)) {
                TextView header = new TextView(this);
                header.setText(group);
                header.setTextColor(ContextCompat.getColor(this, R.color.tdt_text_secondary));
                header.setTextSize(12);
                header.setTypeface(null, Typeface.BOLD);
                header.setPadding(dp(4), dp(12), dp(4), dp(6));
                transactionListContainer.addView(header);
                previousGroup = group;
            }

            View row = inflater.inflate(R.layout.item_transaction_history,
                    transactionListContainer, false);
            bindTransactionRow(row, transaction);
            row.setOnClickListener(v -> showTransactionDetails(transaction));
            transactionListContainer.addView(row);
        }
    }

    private String groupLabel(AccountTransaction transaction) {
        String group = transaction.getGroupHeader();
        if (group != null && !group.trim().isEmpty()) return group;
        String dateTime = transaction.getDateTimeLabel();
        if (dateTime != null && dateTime.contains("•")) return dateTime.substring(0, dateTime.indexOf("•")).trim();
        return "Giao dịch";
    }

    private void bindTransactionRow(View row, AccountTransaction transaction) {
        TextView icon = row.findViewById(R.id.tv_tx_icon);
        FrameLayout iconContainer = row.findViewById(R.id.tx_icon_container);
        TextView title = row.findViewById(R.id.tv_tx_title);
        TextView meta = row.findViewById(R.id.tv_tx_meta);
        TextView status = row.findViewById(R.id.tv_tx_status);
        TextView amount = row.findViewById(R.id.tv_tx_amount);
        TextView category = row.findViewById(R.id.tv_tx_category);

        String type = transaction.getCategory() == null
                ? "" : transaction.getCategory().toUpperCase(Locale.ROOT);
        int iconBackground;
        String iconText;
        if (transaction.getAmount() >= 0) {
            iconBackground = R.drawable.bg_tx_history_icon_income;
            iconText = "↓";
        } else if (type.contains("TOPUP")) {
            iconBackground = R.drawable.bg_tx_history_icon_phone;
            iconText = "ĐT";
        } else if (type.contains("BILL") || type.contains("PAYMENT")) {
            iconBackground = R.drawable.bg_tx_history_icon_bill;
            iconText = "₫";
        } else {
            iconBackground = R.drawable.bg_tx_history_icon_transfer;
            iconText = "↑";
        }

        iconContainer.setBackgroundResource(iconBackground);
        icon.setText(iconText);
        title.setText(transaction.getTitle() == null || transaction.getTitle().trim().isEmpty()
                ? "Giao dịch" : transaction.getTitle());

        BankAccount account = findAccount(transaction.getAccountId());
        String accountNumber = account == null ? "" : maskAccountNumber(account.getAccountNumber());
        String metaText = transaction.getDateTimeLabel() == null ? "" : transaction.getDateTimeLabel();
        if (!accountNumber.isEmpty()) metaText += " • " + accountNumber;
        meta.setText(metaText);

        status.setText(statusLabel(transaction.getStatus()));
        status.setTextColor(ContextCompat.getColor(this, statusColor(transaction.getStatus())));
        amount.setText(FinancialCalculator.formatSignedVnd(transaction.getAmount()));
        amount.setTextColor(ContextCompat.getColor(this,
                transaction.getAmount() >= 0 ? R.color.tdt_success : R.color.tdt_primary_container));
        category.setText(categoryLabel(type));
        category.setBackgroundResource(transaction.getAmount() >= 0
                ? R.drawable.bg_tx_history_badge_income : R.drawable.bg_tx_history_badge);
    }

    private String statusLabel(String status) {
        if (status == null) return "Không rõ trạng thái";
        switch (status.toUpperCase(Locale.ROOT)) {
            case "SUCCESS":
            case "COMPLETED":
                return "Thành công";
            case "PENDING":
            case "PROCESSING":
                return "Đang xử lý";
            case "FAILED":
            case "REJECTED":
                return "Thất bại";
            case "REVERSED":
            case "REFUNDED":
                return "Đã hoàn tiền";
            default:
                return status;
        }
    }

    private int statusColor(String status) {
        if (status != null && ("SUCCESS".equalsIgnoreCase(status)
                || "COMPLETED".equalsIgnoreCase(status))) return R.color.tdt_success;
        if (status != null && ("FAILED".equalsIgnoreCase(status)
                || "REJECTED".equalsIgnoreCase(status))) return R.color.tdt_error;
        return R.color.tdt_text_secondary;
    }

    private String categoryLabel(String type) {
        if (type.contains("TRANSFER")) return "Chuyển khoản";
        if (type.contains("TOPUP")) return "Nạp tiền điện thoại";
        if (type.contains("BILL")) return "Hóa đơn";
        if (type.contains("FLIGHT")) return "Vé máy bay";
        if (type.contains("HOTEL")) return "Khách sạn";
        if (type.contains("MOVIE")) return "Vé xem phim";
        if (type.contains("SHOP")) return "Mua sắm";
        if (type.contains("GIFT")) return "Quà tặng";
        if (type.contains("INSURANCE")) return "Bảo hiểm";
        if (type.contains("PAYMENT")) return "Thanh toán";
        if (type.contains("INTEREST")) return "Tiền lãi";
        if (type.contains("DEPOSIT")) return "Nộp tiền";
        if (type.contains("WITHDRAW")) return "Rút tiền";
        if (type.contains("LOAN")) return "Khoản vay";
        return type.isEmpty() ? "Giao dịch" : type;
    }

    private void showTransactionDetails(AccountTransaction transaction) {
        BankAccount account = findAccount(transaction.getAccountId());
        String accountText = account == null ? transaction.getAccountId() : accountLabel(account);
        String message = "Mã giao dịch: " + safeValue(transaction.getTransactionId())
                + "\nTài khoản: " + safeValue(accountText)
                + "\nThời gian: " + safeValue(transaction.getDateTimeLabel())
                + "\nLoại giao dịch: " + categoryLabel(transaction.getCategory() == null
                        ? "" : transaction.getCategory().toUpperCase(Locale.ROOT))
                + "\nTrạng thái: " + statusLabel(transaction.getStatus())
                + "\nSố tiền: " + FinancialCalculator.formatSignedVnd(transaction.getAmount());

        new AlertDialog.Builder(this)
                .setTitle(transaction.getTitle() == null ? "Chi tiết giao dịch" : transaction.getTitle())
                .setMessage(message)
                .setPositiveButton("Đóng", null)
                .show();
    }

    private String safeValue(String value) {
        return value == null || value.trim().isEmpty() ? "Chưa có dữ liệu" : value;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
