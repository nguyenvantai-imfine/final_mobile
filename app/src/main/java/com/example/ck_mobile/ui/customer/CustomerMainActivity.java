package com.example.ck_mobile.ui.customer;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.example.ck_mobile.R;
import com.example.ck_mobile.model.BankAccount;
import com.example.ck_mobile.repository.AccountRepository;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.google.firebase.auth.FirebaseUser;

import android.widget.Toast;

import java.util.List;

public class CustomerMainActivity extends BaseSecureActivity {

    private TextView tvCustomerName;
    private TextView tvTotalBalance;
    private boolean isBalanceVisible = true;
    private AccountRepository accountRepository;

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
        accountRepository = new AccountRepository();

        loadCustomerInfoFromFirestore();
        bindCustomerActions();
    }

    private void loadCustomerInfoFromFirestore() {
        FirebaseUser currentUser = auth.getCurrentUser();
        if (currentUser == null || tvCustomerName == null) return;

        String fallbackEmail = currentUser.getEmail() != null ? currentUser.getEmail() : "";
        db.collection("users")
                .document(currentUser.getUid())
                .get()
                .addOnSuccessListener(this, snapshot -> {
                    if (snapshot != null && snapshot.exists()) {
                        String fullName = snapshot.getString("fullName");
                        String email = snapshot.getString("email");
                        String displayName = (fullName != null && !fullName.trim().isEmpty())
                                ? fullName.trim()
                                : fallbackEmail;
                        String displayEmail = (email != null && !email.trim().isEmpty())
                                ? email.trim()
                                : fallbackEmail;

                        if (!displayName.isEmpty() && !displayEmail.isEmpty()) {
                            tvCustomerName.setText(displayName + " (" + displayEmail + ")");
                        } else if (!displayName.isEmpty()) {
                            tvCustomerName.setText(displayName);
                        }
                    }
                });
    }

    private void openMortgageAccount() {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            Toast.makeText(this, "Phiên đăng nhập đã hết hạn.", Toast.LENGTH_SHORT).show();
            return;
        }

        accountRepository.getCustomerAccounts(user.getUid(), new AccountRepository.AccountsCallback() {
            @Override
            public void onSuccess(List<BankAccount> accounts) {
                BankAccount mortgage = null;
                BankAccount checking = null;
                for (BankAccount account : accounts) {
                    if (BankAccount.TYPE_MORTGAGE.equalsIgnoreCase(account.getAccountType())) {
                        mortgage = account;
                    } else if (BankAccount.TYPE_CHECKING.equalsIgnoreCase(account.getAccountType())) {
                        checking = account;
                    }
                }

                if (mortgage == null) {
                    Toast.makeText(CustomerMainActivity.this,
                            "Không tìm thấy tài khoản vay thế chấp.", Toast.LENGTH_SHORT).show();
                    return;
                }

                Intent intent = new Intent(CustomerMainActivity.this, MortgageDetailActivity.class);
                intent.putExtra(CustomerAccountsActivity.EXTRA_ACCOUNT_DATA, mortgage);
                if (checking != null) {
                    intent.putExtra(CustomerAccountsActivity.EXTRA_CHECKING_ACCOUNT, checking);
                }
                startActivity(intent);
            }

            @Override
            public void onError(String message) {
                Toast.makeText(CustomerMainActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void bindCustomerActions() {
        View btnToggleBalance = findViewById(R.id.btn_toggle_balance);
        if (btnToggleBalance != null && tvTotalBalance != null) {
            final String initialBalanceText = tvTotalBalance.getText().toString();
            btnToggleBalance.setOnClickListener(v -> {
                isBalanceVisible = !isBalanceVisible;
                tvTotalBalance.setText(isBalanceVisible ? initialBalanceText : "••••••••");
            });
        }

        View btnManageAccounts = findViewById(R.id.btn_manage_accounts);
        if (btnManageAccounts != null) {
            btnManageAccounts.setOnClickListener(v ->
                    startActivity(new Intent(this, CustomerAccountsActivity.class)));
        }

        View navAccounts = findViewById(R.id.nav_cust_accounts);
        if (navAccounts != null) {
            navAccounts.setOnClickListener(v ->
                    startActivity(new Intent(this, CustomerAccountsActivity.class)));
        }

        View cardChecking = findViewById(R.id.card_acc_checking);
        if (cardChecking != null) {
            cardChecking.setOnClickListener(v ->
                    startActivity(new Intent(this, CheckingDetailActivity.class)));
        }

        View cardSaving = findViewById(R.id.card_acc_saving);
        if (cardSaving != null) {
            cardSaving.setOnClickListener(v ->
                    startActivity(new Intent(this, SavingDetailActivity.class)));
        }

        View cardMortgage = findViewById(R.id.card_acc_mortgage);
        if (cardMortgage != null) {
            cardMortgage.setOnClickListener(v -> openMortgageAccount()));
        }

        int[] developingIds = {
                R.id.btn_top_notifications,
                R.id.card_top_avatar,
                R.id.btn_hero_search,
                R.id.btn_top_notifications,
                R.id.btn_quick_deposit_withdraw,
                R.id.btn_quick_transfer,
                R.id.btn_quick_pay_bill,
                R.id.btn_quick_scan_qr,
                R.id.nav_cust_utilities,
                R.id.btn_all_transactions,
                R.id.util_electricity,
                R.id.util_water,
                R.id.util_topup_phone,
                R.id.util_movie_ticket,
                R.id.util_flight,
                R.id.util_hotel,
                R.id.util_shopping,
                R.id.util_branches,
                R.id.tx_item_1,
                R.id.tx_item_2,
                R.id.tx_item_3,
                R.id.nav_cust_utilities,
                R.id.btn_chatbot_fab,
                R.id.nav_cust_profile
        };

        View.OnClickListener devListener = v -> AuthSessionHelper.showDevelopingToast(this);
        for (int id : developingIds) {
            View target = findViewById(id);
            if (target != null) {
                target.setOnClickListener(devListener);
            }
        }
    }
}