package com.example.ck_mobile.ui.customer;

import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.example.ck_mobile.R;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.EmailAuthProvider;
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException;
import com.google.firebase.auth.FirebaseUser;

public class ChangePasswordActivity extends BaseSecureActivity {
    private EditText etCurrent;
    private EditText etNew;
    private EditText etConfirm;
    private MaterialButton btnSubmit;

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_CUSTOMER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_change_password);

        etCurrent = findViewById(R.id.et_current_password);
        etNew = findViewById(R.id.et_new_password);
        etConfirm = findViewById(R.id.et_confirm_password);
        btnSubmit = findViewById(R.id.btn_submit);

        View back = findViewById(R.id.btn_back);
        if (back != null) back.setOnClickListener(v -> finish());
        btnSubmit.setOnClickListener(v -> changePassword());
    }

    private void changePassword() {
        String currentPassword = value(etCurrent);
        String newPassword = value(etNew);
        String confirmation = value(etConfirm);

        if (currentPassword.isEmpty()) {
            etCurrent.setError("Vui lòng nhập mật khẩu hiện tại.");
            etCurrent.requestFocus();
            return;
        }
        if (!isStrongPassword(newPassword)) {
            etNew.setError("Mật khẩu mới cần tối thiểu 8 ký tự, có chữ hoa, chữ thường và ký tự đặc biệt.");
            etNew.requestFocus();
            return;
        }
        if (newPassword.equals(currentPassword)) {
            etNew.setError("Mật khẩu mới phải khác mật khẩu hiện tại.");
            etNew.requestFocus();
            return;
        }
        if (!newPassword.equals(confirmation)) {
            etConfirm.setError("Mật khẩu xác nhận không khớp.");
            etConfirm.requestFocus();
            return;
        }

        FirebaseUser user = auth.getCurrentUser();
        if (user == null || user.getEmail() == null) {
            Toast.makeText(this, "Không xác định được tài khoản. Vui lòng đăng nhập lại.",
                    Toast.LENGTH_LONG).show();
            return;
        }

        setSubmitting(true);
        // Firebase requires a recent sign-in for password changes. Reauthenticate first.
        user.reauthenticate(EmailAuthProvider.getCredential(user.getEmail(), currentPassword))
                .addOnSuccessListener(unused -> user.updatePassword(newPassword)
                        .addOnSuccessListener(done -> {
                            if (isFinishing() || isDestroyed()) return;
                            Toast.makeText(this, "Đổi mật khẩu thành công.", Toast.LENGTH_SHORT).show();
                            finish();
                        })
                        .addOnFailureListener(this::showPasswordError))
                .addOnFailureListener(this::showPasswordError);
    }

    private void showPasswordError(Exception error) {
        if (isFinishing() || isDestroyed()) return;
        setSubmitting(false);
        if (error instanceof FirebaseAuthRecentLoginRequiredException) {
            Toast.makeText(this, "Phiên xác thực đã cũ. Vui lòng đăng xuất và đăng nhập lại.",
                    Toast.LENGTH_LONG).show();
        } else {
            Toast.makeText(this, "Không thể đổi mật khẩu. Hãy kiểm tra mật khẩu hiện tại và thử lại.",
                    Toast.LENGTH_LONG).show();
        }
    }

    private boolean isStrongPassword(String password) {
        return password.length() >= 8
                && password.matches(".*[A-Z].*")
                && password.matches(".*[a-z].*")
                && password.matches(".*[^A-Za-z0-9].*");
    }

    private String value(EditText input) {
        return input.getText() == null ? "" : input.getText().toString();
    }

    private void setSubmitting(boolean submitting) {
        btnSubmit.setEnabled(!submitting);
        btnSubmit.setText(submitting ? "Đang xác thực..." : getString(R.string.change_password_submit_button));
    }
}
