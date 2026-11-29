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
import com.google.firebase.firestore.FirebaseFirestoreException;

import java.util.HashMap;
import java.util.Map;

public class EditProfileActivity extends BaseSecureActivity {
    private TextInputEditText etFullName;
    private TextInputEditText etPhone;
    private TextInputEditText etAddress;
    private MaterialButton btnSave;

    private String initialFullName = "";
    private String initialAddress = "";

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

        // Phone is a login alias. Keep it visible, but do not allow editing here.
        etPhone.setEnabled(false);
        etPhone.setFocusable(false);
        etPhone.setClickable(false);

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

        String uid = auth.getCurrentUser().getUid();
        db.collection("users").document(uid).get()
                .addOnSuccessListener(snapshot -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (!snapshot.exists()) {
                        Toast.makeText(this, "Không tìm thấy hồ sơ khách hàng.", Toast.LENGTH_LONG).show();
                        finish();
                        return;
                    }

                    initialFullName = stringOrEmpty(snapshot.getString("fullName"));
                    initialAddress = stringOrEmpty(snapshot.getString("address"));

                    etFullName.setText(initialFullName);
                    etPhone.setText(stringOrEmpty(snapshot.getString("phone")));
                    etAddress.setText(initialAddress);
                    btnSave.setEnabled(true);
                })
                .addOnFailureListener(error -> {
                    if (!isFinishing() && !isDestroyed()) {
                        Toast.makeText(this, "Không thể tải hồ sơ. Vui lòng kiểm tra kết nối và thử lại.",
                                Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void submitProfile() {
        if (auth.getCurrentUser() == null) {
            Toast.makeText(this, "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.",
                    Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        String fullName = value(etFullName);
        String address = value(etAddress);

        if (fullName.length() < 2 || fullName.length() > 80) {
            etFullName.setError("Họ và tên phải từ 2 đến 80 ký tự.");
            etFullName.requestFocus();
            return;
        }
        if (address.length() < 5 || address.length() > 200) {
            etAddress.setError("Địa chỉ phải từ 5 đến 200 ký tự.");
            etAddress.requestFocus();
            return;
        }

        Map<String, Object> updates = new HashMap<>();
        if (!fullName.equals(initialFullName)) {
            updates.put("fullName", fullName);
        }
        if (!address.equals(initialAddress)) {
            updates.put("address", address);
        }

        if (updates.isEmpty()) {
            Toast.makeText(this, "Thông tin hồ sơ chưa có thay đổi.", Toast.LENGTH_SHORT).show();
            return;
        }

        String uid = auth.getCurrentUser().getUid();
        setSaving(true);
        db.collection("users").document(uid).update(updates)
                .addOnSuccessListener(unused -> {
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
        if (error instanceof FirebaseFirestoreException) {
            FirebaseFirestoreException.Code code = ((FirebaseFirestoreException) error).getCode();
            if (code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                return "Tài khoản không có quyền cập nhật hồ sơ. Vui lòng kiểm tra trạng thái tài khoản.";
            }
            if (code == FirebaseFirestoreException.Code.UNAUTHENTICATED) {
                return "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.";
            }
            if (code == FirebaseFirestoreException.Code.NOT_FOUND) {
                return "Không tìm thấy hồ sơ khách hàng.";
            }
            if (code == FirebaseFirestoreException.Code.UNAVAILABLE) {
                return "Không có kết nối đến dịch vụ. Vui lòng thử lại.";
            }
        }
        return "Không thể cập nhật hồ sơ. Vui lòng kiểm tra kết nối và thử lại.";
    }

    private String value(TextInputEditText input) {
        return input.getText() == null ? "" : input.getText().toString().trim();
    }

    private String stringOrEmpty(String value) {
        return value == null ? "" : value;
    }
}
