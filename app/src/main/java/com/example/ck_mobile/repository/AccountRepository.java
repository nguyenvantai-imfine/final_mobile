package com.example.ck_mobile.repository;

import com.example.ck_mobile.model.AccountTransaction;
import com.example.ck_mobile.model.BankAccount;
import com.example.ck_mobile.model.MortgageInstallment;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Read-only repository for the approved root-level Firestore schema.
 *
 * General account/ledger mutations are not exposed by this read repository.
 * Explicit T25/T26 coursework-only demo flows use separate repositories and narrowly
 * paired Firestore Rules; their local OTP is not trusted production authentication.
 * All real-money financial operations still require a trusted backend.
 */
public class AccountRepository {

    public interface AccountsCallback {
        void onSuccess(List<BankAccount> accounts);
        void onError(String message);
    }

    public interface SingleAccountCallback {
        void onSuccess(BankAccount account);
        void onError(String message);
    }

    public interface TransactionsCallback {
        void onSuccess(List<AccountTransaction> transactions);
        void onError(String message);
    }

    public interface ActionCallback {
        void onSuccess(String message);
        void onError(String message);
    }

    public interface InstallmentsCallback {
        void onSuccess(List<MortgageInstallment> installments);
        void onError(String message);
    }

    private final FirebaseFirestore db;

    public AccountRepository() {
        this.db = FirebaseFirestore.getInstance();
    }

    /** Read customer accounts from /accounts where ownerUid matches the signed-in UID. */
    public void getCustomerAccounts(String uid, AccountsCallback callback) {
        if (uid == null || uid.trim().isEmpty()) {
            callback.onError("Không xác định được người dùng.");
            return;
        }

        db.collection("accounts")
                .whereEqualTo("ownerUid", uid)
                .get()
                .addOnSuccessListener(snapshot -> {
                    List<DocumentSnapshot> documents = snapshot == null
                            ? Collections.emptyList() : snapshot.getDocuments();
                    loadActiveRates(rates -> {
                        List<BankAccount> accounts = new ArrayList<>();
                        for (DocumentSnapshot document : documents) {
                            BankAccount account = mapAccount(document, uid, rates);
                            if (account != null) accounts.add(account);
                        }
                        callback.onSuccess(accounts);
                    });
                })
                .addOnFailureListener(e ->
                        callback.onError("Lỗi tải danh sách tài khoản: " + readableError(e)));
    }

    /** Read one root-level account document. Firestore Rules enforce owner/officer access. */
    public void getAccountById(String uid, String accountId, SingleAccountCallback callback) {
        if (uid == null || uid.trim().isEmpty() || accountId == null || accountId.trim().isEmpty()) {
            callback.onError("Thiếu thông tin người dùng hoặc tài khoản.");
            return;
        }

        db.collection("accounts").document(accountId)
                .get()
                .addOnSuccessListener(document -> {
                    if (document == null || !document.exists()) {
                        callback.onError("Không tìm thấy thông tin tài khoản.");
                        return;
                    }
                    String ownerUid = document.getString("ownerUid");
                    if (!uid.equals(ownerUid)) {
                        callback.onError("Bạn không có quyền xem tài khoản này.");
                        return;
                    }
                    loadActiveRates(rates -> {
                        BankAccount account = mapAccount(document, uid, rates);
                        if (account == null) {
                            callback.onError("Dữ liệu tài khoản không hợp lệ.");
                        } else {
                            callback.onSuccess(account);
                        }
                    });
                })
                .addOnFailureListener(e ->
                        callback.onError("Lỗi tải chi tiết tài khoản: " + readableError(e)));
    }

    /** Read immutable ledger entries from /transactions for the selected account. */
    public void getCheckingTransactions(String uid, String accountId, TransactionsCallback callback) {
        if (uid == null || uid.trim().isEmpty() || accountId == null || accountId.trim().isEmpty()) {
            callback.onError("Thiếu thông tin người dùng hoặc tài khoản.");
            return;
        }

        db.collection("transactions")
                .whereEqualTo("ownerUid", uid)
                .whereEqualTo("accountId", accountId)
                .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
                .get()
                .addOnSuccessListener(snapshot -> {
                    List<AccountTransaction> transactions = new ArrayList<>();
                    if (snapshot != null) {
                        for (DocumentSnapshot document : snapshot.getDocuments()) {
                            AccountTransaction transaction = mapTransaction(document);
                            if (transaction != null) transactions.add(transaction);
                        }
                    }
                    callback.onSuccess(transactions);
                })
                .addOnFailureListener(e ->
                        callback.onError("Lỗi tải biến động số dư: " + readableError(e)));
    }

    /** Load the latest transactions for the signed-in customer across their own accounts. */
    public void getRecentTransactions(String uid, int limit, TransactionsCallback callback) {
        if (uid == null || uid.trim().isEmpty()) {
            callback.onError("Không xác định được người dùng.");
            return;
        }
        db.collection("transactions")
                .whereEqualTo("ownerUid", uid)
                .get()
                .addOnSuccessListener(snapshot -> {
                    List<AccountTransaction> transactions = new ArrayList<>();
                    if (snapshot != null) {
                        for (DocumentSnapshot document : snapshot.getDocuments()) {
                            AccountTransaction item = mapTransaction(document);
                            if (item != null) transactions.add(item);
                        }
                    }
                    Collections.sort(transactions,
                            (left, right) -> Long.compare(right.getTimestamp(), left.getTimestamp()));
                    int safeLimit = Math.max(0, limit);
                    if (transactions.size() > safeLimit) {
                        transactions = new ArrayList<>(transactions.subList(0, safeLimit));
                    }
                    callback.onSuccess(transactions);
                })
                .addOnFailureListener(error ->
                        callback.onError("Lỗi tải giao dịch gần đây: " + readableError(error)));
    }

    /** Read persisted mortgage schedule rows from the root /loan_installments collection. */
    public void getMortgageInstallments(String uid, String accountId, double initialPrincipal,
                                        InstallmentsCallback callback) {
        if (uid == null || uid.trim().isEmpty() || accountId == null || accountId.trim().isEmpty()) {
            callback.onError("Thiếu thông tin người dùng hoặc khoản vay.");
            return;
        }

        db.collection("loan_installments")
                .whereEqualTo("accountId", accountId)
                .orderBy("installmentNumber")
                .get()
                .addOnSuccessListener(snapshot -> {
                    List<MortgageInstallment> installments = new ArrayList<>();
                    double principalScheduled = 0;
                    if (snapshot != null) {
                        for (DocumentSnapshot document : snapshot.getDocuments()) {
                            MortgageInstallment item = mapInstallment(document, initialPrincipal, principalScheduled);
                            if (item != null) {
                                principalScheduled += item.getPrincipalAmount();
                                installments.add(item);
                            }
                        }
                    }
                    callback.onSuccess(installments);
                })
                .addOnFailureListener(e ->
                        callback.onError("Lỗi tải lịch trả nợ: " + readableError(e)));
    }

    private MortgageInstallment mapInstallment(DocumentSnapshot document, double initialPrincipal,
                                               double principalScheduledBefore) {
        if (document == null || !document.exists()) return null;
        Integer installmentNumber = integer(document, "installmentNumber");
        Double principal = number(document, "principalAmount");
        Double interest = number(document, "interestAmount");
        if (installmentNumber == null || principal == null || interest == null) return null;

        Date dueDate = toDate(document.get("dueDate"));
        MortgageInstallment item = new MortgageInstallment();
        item.setPeriodNumber(installmentNumber);
        item.setTotalPeriods(0);
        item.setYear(dueDate != null ? Integer.parseInt(
                new SimpleDateFormat("yyyy", Locale.US).format(dueDate)) : 0);
        item.setDueDate(formatDate(document.get("dueDate"), "dd/MM/yyyy"));
        item.setPrincipalAmount(principal);
        item.setInterestAmount(interest);
        Double totalDue = number(document, "totalDue");
        item.setTotalAmount(totalDue != null ? totalDue : principal + interest);
        item.setRemainingBalance(Math.max(0, initialPrincipal - principalScheduledBefore - principal));
        item.setStatus(document.getString("status"));
        item.setReceiptCode(document.getString("transactionId") != null
                ? document.getString("transactionId") : "MTG-" + installmentNumber);
        return item;
    }

    /**
     * No client-side Firestore write is allowed for account preferences in the current Rules.
     * Replace these callbacks with a trusted backend endpoint once its contract is confirmed.
     */
    public void updateOnlinePaymentToggle(String uid, String accountId, boolean enabled, ActionCallback callback) {
        rejectUntilBackend(callback);
    }

    public void updateSavingRenewalOption(String uid, String accountId, String newOption, ActionCallback callback) {
        rejectUntilBackend(callback);
    }

    public void topUpSavingFromChecking(String uid, BankAccount checking, BankAccount saving,
                                        double topUpAmount, ActionCallback callback) {
        rejectUntilBackend(callback);
    }

    public void updateMortgageAutoDebit(String uid, String mortgageAccountId, boolean enabled, ActionCallback callback) {
        rejectUntilBackend(callback);
    }

    public void payMortgageInstallment(String uid, BankAccount checking, BankAccount mortgage,
                                       double principalPaid, double totalPaid, ActionCallback callback) {
        rejectUntilBackend(callback);
    }

    private void rejectUntilBackend(ActionCallback callback) {
        if (callback != null) {
            callback.onError("Chức năng này cần API backend bảo mật. Ứng dụng chưa được phép tự ghi số dư hoặc giao dịch vào Firestore.");
        }
    }

    private interface RatesCallback {
        void onLoaded(Map<String, Double> rates);
    }

    private void loadActiveRates(RatesCallback callback) {
        db.collection("rates")
                .whereEqualTo("active", true)
                .get()
                .addOnSuccessListener(snapshot -> {
                    Map<String, Double> rates = new HashMap<>();
                    if (snapshot != null) {
                        for (DocumentSnapshot document : snapshot.getDocuments()) {
                            Double rate = number(document, "annualRateBps");
                            if (rate != null) rates.put(document.getId(), rate / 100.0);
                        }
                    }
                    callback.onLoaded(rates);
                })
                .addOnFailureListener(error -> callback.onLoaded(Collections.emptyMap()));
    }

    private BankAccount mapAccount(DocumentSnapshot document, String uid, Map<String, Double> rates) {
        if (document == null || !document.exists()) return null;

        String type = document.getString("type");
        if (type == null) return null;

        BankAccount account = new BankAccount();
        account.setAccountId(document.getId());
        account.setUserId(uid);
        account.setAccountType(type);
        account.setAccountNumber(document.getString("number"));
        account.setStatus(document.getString("status"));

        String title;
        if (BankAccount.TYPE_CHECKING.equalsIgnoreCase(type)) {
            title = "Tài khoản thanh toán";
            double ledgerBalance = valueOrZero(number(document, "balance"));
            double availableBalance = valueOrDefault(number(document, "availableBalance"), ledgerBalance);
            account.setBalance(availableBalance);
            account.setActualBalance(ledgerBalance);
            account.setHoldBalance(valueOrZero(number(document, "holdAmount")));
        } else if (BankAccount.TYPE_SAVING.equalsIgnoreCase(type)) {
            title = "Tài khoản tiết kiệm";
            account.setBalance(valueOrZero(number(document, "balance")));
            String rateId = document.getString("rateId");
            if (rateId != null && rates.containsKey(rateId)) {
                account.setInterestRate(rates.get(rateId));
            } else {
                Double rateBps = number(document, "annualRateBps");
                if (rateBps != null) account.setInterestRate(rateBps / 100.0);
            }
        } else if (BankAccount.TYPE_MORTGAGE.equalsIgnoreCase(type)) {
            title = "Khoản vay thế chấp";
            Double outstanding = number(document, "outstandingPrincipal");
            account.setBalance(outstanding != null ? outstanding : valueOrZero(number(document, "balance")));
            account.setInitialPrincipal(valueOrZero(number(document, "loanAmount")));
            Double rateBps = number(document, "annualRateBps");
            if (rateBps != null) account.setInterestRate(rateBps / 100.0);
            Integer termYears = integer(document, "termYears");
            if (termYears != null) account.setTotalInstallments(termYears * 12);
        } else {
            title = type;
            account.setBalance(valueOrZero(number(document, "balance")));
        }
        account.setTitle(title);

        Integer termMonths = integer(document, "termMonths");
        if (termMonths != null) account.setTermMonths(termMonths);
        Date startDate = toDate(document.get("startDate"));
        account.setOpenedDate(formatDate(document.get("startDate"), "dd/MM/yyyy"));
        account.setMaturityDate(formatDate(document.get("maturityDate"), "dd/MM/yyyy"));
        if (BankAccount.TYPE_SAVING.equalsIgnoreCase(type) && startDate != null) {
            account.setElapsedMonths(completedMonthsBetween(startDate, new Date()));
        }
        return account;
    }

    private AccountTransaction mapTransaction(DocumentSnapshot document) {
        if (document == null || !document.exists()) return null;

        String type = document.getString("type");
        String description = document.getString("description");
        Boolean credit = document.getBoolean("credit");
        Double amount = number(document, "amount");
        if (amount == null) return null;

        Date createdAt = toDate(document.get("createdAt"));
        long timestamp = createdAt != null ? createdAt.getTime() : 0L;
        double displayAmount = amount;
        if ("INTERBANK_TRANSFER".equals(type) && !Boolean.TRUE.equals(credit)) {
            Double fee = number(document, "fee");
            if (fee != null) displayAmount += fee;
        }
        double signedAmount = Boolean.TRUE.equals(credit) ? displayAmount : -displayAmount;
        String title;
        if ("INTERBANK_TRANSFER".equals(type)) {
            String bankName = document.getString("toBankName");
            title = "Chuyển liên ngân hàng"
                    + (bankName == null || bankName.trim().isEmpty() ? "" : " • " + bankName);
            if (description != null && !description.trim().isEmpty()) {
                title += " • " + description.trim();
            }
        } else {
            title = description != null && !description.trim().isEmpty()
                    ? description : (type != null ? type : "Giao dịch");
        }
        String dateLabel = createdAt != null
                ? new SimpleDateFormat("dd/MM/yyyy • HH:mm", new Locale("vi", "VN")).format(createdAt)
                : "";
        String groupLabel = createdAt != null ? groupLabel(createdAt) : "";

        return new AccountTransaction(
                document.getId(),
                document.getString("accountId"),
                title,
                dateLabel,
                groupLabel,
                signedAmount,
                document.getString("status"),
                type,
                timestamp
        );
    }

    private int completedMonthsBetween(Date start, Date end) {
        java.util.Calendar from = java.util.Calendar.getInstance();
        from.setTime(start);
        java.util.Calendar to = java.util.Calendar.getInstance();
        to.setTime(end);
        int months = (to.get(java.util.Calendar.YEAR) - from.get(java.util.Calendar.YEAR)) * 12
                + to.get(java.util.Calendar.MONTH) - from.get(java.util.Calendar.MONTH);
        if (to.get(java.util.Calendar.DAY_OF_MONTH) < from.get(java.util.Calendar.DAY_OF_MONTH)) {
            months--;
        }
        return Math.max(0, months);
    }

    private String groupLabel(Date date) {
        SimpleDateFormat dayFormat = new SimpleDateFormat("dd/MM/yyyy", new Locale("vi", "VN"));
        String datePart = dayFormat.format(date);
        String today = dayFormat.format(new Date());
        if (today.equals(datePart)) return "Hôm nay, " + datePart;
        long days = (System.currentTimeMillis() - date.getTime()) / 86_400_000L;
        if (days == 1) return "Hôm qua, " + datePart;
        return datePart;
    }

    private String formatDate(Object value, String pattern) {
        Date date = toDate(value);
        return date == null ? "" : new SimpleDateFormat(pattern, new Locale("vi", "VN")).format(date);
    }

    private Date toDate(Object value) {
        if (value instanceof Timestamp) return ((Timestamp) value).toDate();
        if (value instanceof Date) return (Date) value;
        return null;
    }

    private Double number(DocumentSnapshot document, String field) {
        Object value = document.get(field);
        return value instanceof Number ? ((Number) value).doubleValue() : null;
    }

    private Integer integer(DocumentSnapshot document, String field) {
        Object value = document.get(field);
        return value instanceof Number ? ((Number) value).intValue() : null;
    }

    private double valueOrZero(Double value) {
        return value != null ? value : 0.0;
    }

    private double valueOrDefault(Double value, double fallback) {
        return value != null ? value : fallback;
    }

    private String readableError(Exception error) {
        return error != null && error.getLocalizedMessage() != null
                ? error.getLocalizedMessage() : "Vui lòng thử lại.";
    }
}
