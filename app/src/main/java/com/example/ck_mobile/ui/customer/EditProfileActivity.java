package com.example.ck_mobile.ui.customer;

import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.example.ck_mobile.R;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.functions.FirebaseFunctions;
import com.google.firebase.functions.FirebaseFunctionsException;

import java.util.HashMap;
import java.util.Map;

public class EditProfileActivity extends BaseSecureActivity {
    private TextInputEditText etFullName;
    private TextInputEditText etPhone;
    private TextInputEditText etAddress;
    private MaterialButton btnSave;
    private FirebaseFunctions functions;

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_CUSTOMER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_edit_profile);

        etFullName = findViewById(R.id.et_full_name);
        etPhone = findViewById(R.id.et_phone);
        etAddress = findViewById(R.id.et_address);
        btnSave = findViewById(R.id.btn_save_changes);
        functions = FirebaseFunctions.getInstance("asia-southeast1");

        View back = findViewById(R.id.btn_back);
        if (back != null) back.setOnClickListener(v -> finish());
        btnSave.setEnabled(false);
        loadCurrentProfile();
        btnSave.setOnClickListener(v -> submitProfile());
    }

    private void loadCurrentProfile() {
        if (auth.getCurrentUser() == null) {
            finish();
            return;
        }
        db.collection("users").document(auth.getCurrentUser().getUid()).get()
                .addOnSuccessListener(snapshot -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (!snapshot.exists()) {
                        Toast.makeText(this, "Không tìm thấy hồ sơ khách hàng.", Toast.LENGTH_LONG).show();
                        finish();
                        return;
                    }
                    etFullName.setText(snapshot.getString("fullName"));
                    etPhone.setText(snapshot.getString("phone"));
                    etAddress.setText(snapshot.getString("address"));
                    btnSave.setEnabled(true);
                })
                .addOnFailureListener(error -> {
                    if (!isFinishing() && !isDestroyed()) {
                        Toast.makeText(this, "Không thể tải hồ sơ: " + error.getLocalizedMessage(),
                                Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void submitProfile() {
        String fullName = value(etFullName);
        String rawPhone = value(etPhone);
        String address = value(etAddress);
        String phone = AuthSessionHelper.normalizePhone(rawPhone);

        if (fullName.length() < 2 || fullName.length() > 80) {
            etFullName.setError("Họ và tên phải từ 2 đến 80 ký tự.");
            etFullName.requestFocus();
            return;
        }
        if (phone.isEmpty()) {
            etPhone.setError("Số điện thoại Việt Nam không hợp lệ.");
            etPhone.requestFocus();
            return;
        }
        if (address.length() < 5 || address.length() > 200) {
            etAddress.setError("Địa chỉ phải từ 5 đến 200 ký tự.");
            etAddress.requestFocus();
            return;
        }

        Map<String, Object> payload = new HashMap<>();
        payload.put("fullName", fullName);
        payload.put("phone", phone);
        payload.put("address", address);

        setSaving(true);
        functions.getHttpsCallable("updateCustomerProfile").call(payload)
                .addOnSuccessListener(result -> {
                    if (isFinishing() || isDestroyed()) return;
                    Toast.makeText(this, "Cập nhật hồ sơ thành công.", Toast.LENGTH_SHORT).show();
                    setResult(RESULT_OK);
                    finish();
                })
                .addOnFailureListener(error -> {
                    if (isFinishing() || isDestroyed()) return;
                    setSaving(false);
                    Toast.makeText(this, friendlyError(error), Toast.LENGTH_LONG).show();
                });
    }

    private void setSaving(boolean saving) {
        btnSave.setEnabled(!saving);
        btnSave.setText(saving ? "Đang cập nhật..." : getString(R.string.save_changes));
    }

    private String friendlyError(Exception error) {
        if (error instanceof FirebaseFunctionsException) {
            FirebaseFunctionsException.Code code = ((FirebaseFunctionsException) error).getCode();
            if (code == FirebaseFunctionsException.Code.ALREADY_EXISTS) {
                return "Số điện thoại này đã được sử dụng bởi tài khoản khác.";
            }
            if (code == FirebaseFunctionsException.Code.INVALID_ARGUMENT) {
                return "Thông tin hồ sơ không hợp lệ. Vui lòng kiểm tra lại.";
            }
            if (code == FirebaseFunctionsException.Code.UNAUTHENTICATED) {
                return "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.";
            }
            if (code == FirebaseFunctionsException.Code.PERMISSION_DENIED) {
                return "Tài khoản hiện không được phép cập nhật hồ sơ.";
            }
        }
        return "Không thể cập nhật hồ sơ. Vui lòng kiểm tra kết nối và thử lại.";
    }

    private String value(TextInputEditText input) {
        return input.getText() == null ? "" : input.getText().toString().trim();
    }
}
