package com.example.ck_mobile.ui.officer;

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

import com.example.ck_mobile.BuildConfig;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.functions.FirebaseFunctions;
import com.google.android.material.button.MaterialButton;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class OfficerCreateCustomerActivity extends BaseSecureActivity {
    private EditText fullName, email, phone, address, password;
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
        subtitle.setText("Tạo thông tin đăng nhập và tài khoản thanh toán mặc định.");
        subtitle.setTextSize(14);
        subtitle.setPadding(0, dp(8), 0, dp(18));
        root.addView(subtitle);

        fullName = field(root, "Họ và tên", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        email = field(root, "Email đăng nhập", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        phone = field(root, "Số điện thoại", InputType.TYPE_CLASS_PHONE);
        address = field(root, "Địa chỉ", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        password = field(root, "Mật khẩu khởi tạo (ít nhất 8 ký tự)", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);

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
        String name = value(fullName), mail = value(email).toLowerCase(), mobile = AuthSessionHelper.normalizePhone(value(phone));
        String addr = value(address), pass = value(password);
        if (name.length() < 2 || addr.length() < 5 || pass.length() < 8) {
            Toast.makeText(this, "Vui lòng kiểm tra đầy đủ thông tin; mật khẩu tối thiểu 8 ký tự.", Toast.LENGTH_LONG).show();
            return;
        }
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(mail).matches()) {
            Toast.makeText(this, "Email không hợp lệ.", Toast.LENGTH_LONG).show();
            return;
        }
        if (!mobile.matches("^0\\d{9,10}$")) {
            Toast.makeText(this, "Số điện thoại Việt Nam không hợp lệ.", Toast.LENGTH_LONG).show();
            return;
        }
        submitting = true;
        submit.setEnabled(false);
        submit.setText("Đang tạo tài khoản...");
        FirebaseApp secondary = null;
        try {
            secondary = FirebaseApp.initializeApp(this, FirebaseApp.getInstance().getOptions(),
                    "customer-provisioning-" + UUID.randomUUID());
        } catch (Exception e) {
            submitting = false;
            submit.setEnabled(true);
            submit.setText("Tạo khách hàng");
            Toast.makeText(this, "Không thể khởi tạo Firebase phụ: " + e.getMessage(), Toast.LENGTH_LONG).show();
            return;
        }
        final FirebaseApp secondaryApp = secondary;
        FirebaseAuth secondaryAuth = FirebaseAuth.getInstance(secondaryApp);
        if (BuildConfig.USE_FIREBASE_EMULATORS) {
            // The secondary app does not inherit TdtBankApplication's emulator setup.
            try { secondaryAuth.useEmulator("10.0.2.2", 9099); } catch (Exception ignored) {}
        }
        secondaryAuth.createUserWithEmailAndPassword(mail, pass)
                .addOnSuccessListener(result -> {
                    if (result.getUser() == null) {
                        cleanup(secondaryApp, secondaryAuth);
                        finishWithError("Firebase không trả về người dùng mới.");
                        return;
                    }
                    Map<String, Object> data = new HashMap<>();
                    data.put("uid", result.getUser().getUid());
                    data.put("fullName", name);
                    data.put("email", mail);
                    data.put("phone", mobile);
                    data.put("address", addr);
                    FirebaseFunctions.getInstance("asia-southeast1")
                            .getHttpsCallable("createOfficerCustomerProfile")
                            .call(data)
                            .addOnSuccessListener(task -> {
                                cleanup(secondaryApp, secondaryAuth);
                                Toast.makeText(this, "Đã tạo khách hàng và tài khoản thanh toán.", Toast.LENGTH_LONG).show();
                                finish();
                            })
                            .addOnFailureListener(error -> {
                                if (secondaryAuth.getCurrentUser() == null) {
                                    cleanup(secondaryApp, secondaryAuth);
                                    finishWithError("Không thể lưu hồ sơ: " + error.getMessage());
                                    return;
                                }
                                secondaryAuth.getCurrentUser().delete().addOnCompleteListener(ignored -> {
                                    cleanup(secondaryApp, secondaryAuth);
                                    finishWithError("Không thể lưu hồ sơ: " + error.getMessage());
                                });
                            });
                })
                .addOnFailureListener(error -> {
                    cleanup(secondaryApp, secondaryAuth);
                    finishWithError("Không thể tạo tài khoản đăng nhập: " + error.getMessage());
                });
    }

    private void cleanup(FirebaseApp app, FirebaseAuth secondaryAuth) {
        try { secondaryAuth.signOut(); } catch (Exception ignored) {}
        try { app.delete(); } catch (Exception ignored) {}
    }

    private void finishWithError(String message) {
        if (isFinishing() || isDestroyed()) return;
        submitting = false;
        submit.setEnabled(true);
        submit.setText("Tạo khách hàng");
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private String value(EditText edit) { return edit.getText() == null ? "" : edit.getText().toString().trim(); }
    private int dp(int value) { return (int) (value * getResources().getDisplayMetrics().density + 0.5f); }
}
