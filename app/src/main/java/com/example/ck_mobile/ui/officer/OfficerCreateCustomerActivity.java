package com.example.ck_mobile.ui.officer;

import android.app.AlertDialog;
import android.os.Bundle;
import android.text.InputType;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.WriteBatch;

import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public class OfficerCreateCustomerActivity extends BaseSecureActivity {
    private static final String DEFAULT_CUSTOMER_PASSWORD = "demo123456";
    private static final SecureRandom RANDOM = new SecureRandom();

    private EditText fullName, email, phone, address;
    private MaterialButton submit;
    private boolean submitting;

    @Override protected String getRequiredRole() { return AuthSessionHelper.ROLE_OFFICER; }

    @Override protected void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        buildForm();
    }

    private void buildForm() {
        int pad = dp(20);
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);
        root.setBackgroundColor(0xFFF5F7FA);
        scroll.addView(root);
        setContentView(scroll);

        TextView title = new TextView(this);
        title.setText("Tạo tài khoản khách hàng");
        title.setTextSize(22);
        title.setTextColor(0xFF142B4A);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Lưu hồ sơ khách hàng lên Firestore và mở tài khoản thanh toán mặc định.");
        subtitle.setTextSize(14);
        subtitle.setPadding(0, dp(8), 0, dp(14));
        root.addView(subtitle);

        fullName = field(root, "Họ và tên", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        email = field(root, "Email đăng nhập (nên dùng @tdtbank.demo)", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        phone = field(root, "Số điện thoại", InputType.TYPE_CLASS_PHONE);
        address = field(root, "Địa chỉ", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);

        TextView passwordNote = new TextView(this);
        passwordNote.setText("Mật khẩu đăng nhập mặc định cho khách hàng: " + DEFAULT_CUSTOMER_PASSWORD);
        passwordNote.setTextSize(13);
        passwordNote.setTextColor(0xFF142B4A);
        passwordNote.setBackgroundColor(0xFFE8EEF7);
        passwordNote.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams noteParams = new LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT);
        noteParams.topMargin = dp(4);
        root.addView(passwordNote, noteParams);

        submit = new MaterialButton(this);
        submit.setText("Tạo khách hàng");
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, dp(52));
        bp.topMargin = dp(18);
        root.addView(submit, bp);
        submit.setOnClickListener(v -> createCustomer());

        Button cancel = new Button(this);
        cancel.setText("Quay lại");
        root.addView(cancel);
        cancel.setOnClickListener(v -> finish());
    }

    private EditText field(LinearLayout root, String hint, int inputType) {
        EditText edit = new EditText(this);
        edit.setSingleLine(inputType != (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES));
        edit.setHint(hint);
        edit.setInputType(inputType);
        edit.setTextSize(15);
        edit.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.bottomMargin = dp(10);
        root.addView(edit, p);
        return edit;
    }

    private void createCustomer() {
        if (submitting) return;
        String name = value(fullName);
        String mail = value(email).toLowerCase(Locale.ROOT);
        String mobile = AuthSessionHelper.normalizePhone(value(phone));
        String addr = value(address);

        if (name.length() < 2 || name.length() > 80) {
            Toast.makeText(this, "Họ tên phải từ 2 đến 80 ký tự.", Toast.LENGTH_LONG).show();
            return;
        }
        if (mail.length() > 120 || !android.util.Patterns.EMAIL_ADDRESS.matcher(mail).matches()) {
            Toast.makeText(this, "Email không hợp lệ.", Toast.LENGTH_LONG).show();
            return;
        }
        if (!mobile.matches("^0\\d{9,10}$")) {
            Toast.makeText(this, "Số điện thoại Việt Nam không hợp lệ.", Toast.LENGTH_LONG).show();
            return;
        }
        if (addr.length() < 5 || addr.length() > 200) {
            Toast.makeText(this, "Địa chỉ phải từ 5 đến 200 ký tự.", Toast.LENGTH_LONG).show();
            return;
        }

        String actorUid = FirebaseAuth.getInstance().getUid();
        if (actorUid == null || actorUid.trim().isEmpty()) {
            Toast.makeText(this, "Phiên đăng nhập Officer không hợp lệ. Vui lòng đăng nhập lại.", Toast.LENGTH_LONG).show();
            return;
        }

        setSubmitting(true);
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        db.collection("users").whereEqualTo("phone", mobile).limit(1).get()
                .addOnSuccessListener(phoneCheck -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (!phoneCheck.isEmpty()) {
                        finishWithError("Số điện thoại đã được sử dụng.");
                        return;
                    }
                    provisionAuthAndFirestore(db, actorUid, name, mail, mobile, addr);
                })
                .addOnFailureListener(error ->
                        finishWithError("Không thể kiểm tra số điện thoại: " + error.getMessage()));
    }

    private void provisionAuthAndFirestore(FirebaseFirestore db, String actorUid,
                                           String name, String mail, String mobile, String addr) {
        FirebaseApp secondary;
        try {
            secondary = FirebaseApp.initializeApp(this, FirebaseApp.getInstance().getOptions(),
                    "customer-provisioning-" + UUID.randomUUID());
        } catch (Exception e) {
            finishWithError("Không thể khởi tạo Firebase phụ: " + e.getMessage());
            return;
        }
        final FirebaseApp secondaryApp = secondary;
        FirebaseAuth secondaryAuth = FirebaseAuth.getInstance(secondaryApp);
        secondaryAuth.createUserWithEmailAndPassword(mail, DEFAULT_CUSTOMER_PASSWORD)
                .addOnSuccessListener(result -> {
                    if (result.getUser() == null) {
                        cleanup(secondaryApp, secondaryAuth);
                        finishWithError("Firebase không trả về người dùng mới.");
                        return;
                    }
                    String uid = result.getUser().getUid();
                    saveCustomerToFirestore(db, secondaryApp, secondaryAuth, actorUid, uid, name, mail, mobile, addr);
                })
                .addOnFailureListener(error -> {
                    cleanup(secondaryApp, secondaryAuth);
                    finishWithError("Không thể tạo tài khoản đăng nhập: " + error.getMessage());
                });
    }

    private void saveCustomerToFirestore(FirebaseFirestore db, FirebaseApp secondaryApp, FirebaseAuth secondaryAuth,
                                         String actorUid, String uid, String name, String mail, String mobile, String addr) {
        String accountNumber = generateAccountNumber();
        String accountId = "acc_" + accountNumber;
        boolean isDemo = mail.endsWith("@tdtbank.demo");

        WriteBatch batch = db.batch();

        DocumentReference userRef = db.collection("users").document(uid);
        Map<String, Object> userData = new HashMap<>();
        userData.put("fullName", name);
        userData.put("email", mail);
        userData.put("phone", mobile);
        userData.put("address", addr);
        userData.put("accountNumber", accountNumber);
        userData.put("role", AuthSessionHelper.ROLE_CUSTOMER);
        userData.put("status", "ACTIVE");
        userData.put("kycStatus", "NONE");
        userData.put("createdBy", actorUid);
        userData.put("isDemo", isDemo);
        userData.put("createdAt", FieldValue.serverTimestamp());
        userData.put("updatedAt", FieldValue.serverTimestamp());
        batch.set(userRef, userData);

        DocumentReference accountRef = db.collection("accounts").document(accountId);
        Map<String, Object> accountData = new HashMap<>();
        accountData.put("ownerUid", uid);
        accountData.put("number", accountNumber);
        accountData.put("type", "CHECKING");
        accountData.put("status", "ACTIVE");
        accountData.put("isDemo", isDemo);
        accountData.put("balance", 0L);
        accountData.put("availableBalance", 0L);
        accountData.put("holdAmount", 0L);
        accountData.put("createdAt", FieldValue.serverTimestamp());
        accountData.put("updatedAt", FieldValue.serverTimestamp());
        batch.set(accountRef, accountData);

        if (isDemo) {
            Map<String, Object> phoneLookup = new HashMap<>();
            phoneLookup.put("uid", uid);
            phoneLookup.put("email", mail);
            phoneLookup.put("role", AuthSessionHelper.ROLE_CUSTOMER);
            phoneLookup.put("status", "ACTIVE");
            phoneLookup.put("identifierType", "PHONE");
            phoneLookup.put("normalizedValue", mobile);
            phoneLookup.put("isDemo", true);
            batch.set(db.collection("login_lookup").document("phone_" + mobile), phoneLookup);

            Map<String, Object> accountLookupLogin = new HashMap<>();
            accountLookupLogin.put("uid", uid);
            accountLookupLogin.put("email", mail);
            accountLookupLogin.put("role", AuthSessionHelper.ROLE_CUSTOMER);
            accountLookupLogin.put("status", "ACTIVE");
            accountLookupLogin.put("identifierType", "ACCOUNT");
            accountLookupLogin.put("normalizedValue", accountNumber);
            accountLookupLogin.put("isDemo", true);
            batch.set(db.collection("login_lookup").document("acc_" + accountNumber), accountLookupLogin);

            Map<String, Object> recipientLookup = new HashMap<>();
            recipientLookup.put("accountNumber", accountNumber);
            recipientLookup.put("accountId", accountId);
            recipientLookup.put("ownerUid", uid);
            recipientLookup.put("ownerNameMasked", maskName(name));
            recipientLookup.put("status", "ACTIVE");
            recipientLookup.put("isDemo", true);
            batch.set(db.collection("account_lookup").document(accountNumber), recipientLookup);
        }

        DocumentReference auditRef = db.collection("audit_logs").document();
        Map<String, Object> after = new HashMap<>();
        after.put("fullName", name);
        after.put("email", mail);
        after.put("phone", mobile);
        after.put("accountNumber", accountNumber);
        after.put("status", "ACTIVE");

        Map<String, Object> auditData = new HashMap<>();
        auditData.put("logId", auditRef.getId());
        auditData.put("actorUid", actorUid);
        auditData.put("actorRole", AuthSessionHelper.ROLE_OFFICER);
        auditData.put("action", "CREATE_CUSTOMER");
        auditData.put("targetType", "USER");
        auditData.put("targetId", uid);
        auditData.put("detail", "Officer created customer and default checking account.");
        auditData.put("before", new HashMap<String, Object>());
        auditData.put("after", after);
        auditData.put("createdAt", FieldValue.serverTimestamp());
        batch.set(auditRef, auditData);

        batch.commit()
                .addOnSuccessListener(unused -> {
                    cleanup(secondaryApp, secondaryAuth);
                    if (isFinishing() || isDestroyed()) return;
                    setSubmitting(false);
                    new AlertDialog.Builder(this)
                            .setTitle("Tạo khách hàng thành công")
                            .setMessage("Email: " + mail
                                    + "\nSố tài khoản: " + accountNumber
                                    + "\nMật khẩu mặc định: " + DEFAULT_CUSTOMER_PASSWORD
                                    + (isDemo ? "\n\nKhách hàng có thể đăng nhập bằng Email, SĐT hoặc Số tài khoản."
                                              : "\n\nKhách hàng đăng nhập bằng Email và mật khẩu mặc định."))
                            .setCancelable(false)
                            .setPositiveButton("Xong", (dialog, which) -> finish())
                            .show();
                })
                .addOnFailureListener(error -> rollbackAuth(secondaryApp, secondaryAuth,
                        "Không thể lưu hồ sơ lên Firestore: " + error.getMessage()));
    }

    private void rollbackAuth(FirebaseApp secondaryApp, FirebaseAuth secondaryAuth, String message) {
        if (secondaryAuth.getCurrentUser() == null) {
            cleanup(secondaryApp, secondaryAuth);
            finishWithError(message);
            return;
        }
        secondaryAuth.getCurrentUser().delete().addOnCompleteListener(ignored -> {
            cleanup(secondaryApp, secondaryAuth);
            finishWithError(message);
        });
    }

    private String generateAccountNumber() {
        StringBuilder sb = new StringBuilder(12);
        for (int i = 0; i < 12; i++) {
            sb.append(RANDOM.nextInt(10));
        }
        return sb.toString();
    }

    private String maskName(String fullName) {
        String[] parts = fullName.trim().split("\\s+");
        StringBuilder masked = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) masked.append(' ');
            String part = parts[i];
            if (part.length() <= 1) {
                masked.append(part);
            } else {
                masked.append(part.charAt(0)).append("***");
            }
        }
        return masked.toString();
    }

    private void cleanup(FirebaseApp app, FirebaseAuth secondaryAuth) {
        try { secondaryAuth.signOut(); } catch (Exception ignored) {}
        try { app.delete(); } catch (Exception ignored) {}
    }

    private void setSubmitting(boolean active) {
        submitting = active;
        if (submit != null) {
            submit.setEnabled(!active);
            submit.setText(active ? "Đang tạo tài khoản..." : "Tạo khách hàng");
        }
    }

    private void finishWithError(String message) {
        if (isFinishing() || isDestroyed()) return;
        setSubmitting(false);
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private String value(EditText edit) { return edit.getText() == null ? "" : edit.getText().toString().trim(); }
    private int dp(int value) { return (int) (value * getResources().getDisplayMetrics().density + 0.5f); }
}
