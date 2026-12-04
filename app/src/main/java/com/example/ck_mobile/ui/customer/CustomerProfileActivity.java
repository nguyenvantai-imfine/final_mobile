package com.example.ck_mobile.ui.customer;

import android.os.Bundle;
import android.content.Intent;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.example.ck_mobile.R;
import com.example.ck_mobile.repository.BankDataRepository;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class CustomerProfileActivity extends BaseSecureActivity {
    private TextView tvName;
    private TextView tvEmail;
    private TextView tvPhone;
    private TextView tvAddress;
    private TextView tvKyc;
    private TextView tvMemberSince;
    private TextView tvCccd;
    private TextView tvBirthDate;
    private TextView tvTierLabel;
    private TextView tvTierBadge;
    private TextView tvSmartOtp;
    private TextView tvBiometricStatus;
    private BankDataRepository repository;

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_CUSTOMER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_customer_profile);
        repository = new BankDataRepository();

        tvName = findViewById(R.id.tv_profile_customer_name);
        tvEmail = findViewById(R.id.tv_profile_customer_email);
        tvPhone = findViewById(R.id.tv_profile_phone);
        tvAddress = findViewById(R.id.tv_profile_address);
        tvKyc = findViewById(R.id.tv_profile_ekyc_status);
        tvMemberSince = findViewById(R.id.tv_profile_member_since);
        tvCccd = findViewById(R.id.tv_profile_cccd);
        tvBirthDate = findViewById(R.id.tv_profile_birth_date);
        tvTierLabel = findViewById(R.id.tv_profile_tier_label);
        tvTierBadge = findViewById(R.id.tv_profile_tier_badge);
        tvSmartOtp = findViewById(R.id.tv_profile_smart_otp);
        tvBiometricStatus = findViewById(R.id.tv_profile_biometric_status);

        setText(tvName, "Đang tải hồ sơ...");
        setText(tvEmail, "Đang tải...");
        setText(tvPhone, "Đang tải...");
        setText(tvAddress, "Đang tải...");
        setText(tvKyc, "Đang tải trạng thái eKYC...");
        setText(tvMemberSince, "Đang tải...");
        setText(tvCccd, "Chưa có dữ liệu CCCD trên Firestore");
        setText(tvBirthDate, "Chưa có dữ liệu ngày sinh trên Firestore");
        setText(tvTierLabel, "Hạng thành viên chưa được lưu trên Firestore");
        setText(tvTierBadge, "Chưa xếp hạng");
        setText(tvSmartOtp, "Chưa có dữ liệu Smart OTP trên Firestore");
        setText(tvBiometricStatus, "Chưa có trạng thái sinh trắc học trên Firestore");
        CustomerNavigation.bind(this);

        View editProfile = findViewById(R.id.btn_edit_personal_info);
        if (editProfile != null) {
            editProfile.setOnClickListener(v ->
                    startActivity(new Intent(CustomerProfileActivity.this, EditProfileActivity.class)));
        }

        // Customer face-only eKYC enrollment: selfie capture, consent and Firestore submission.
        View securityEkyc = findViewById(R.id.btn_security_ekyc_settings);
        if (securityEkyc != null) {
            securityEkyc.setOnClickListener(v ->
                    startActivity(new Intent(
                            CustomerProfileActivity.this,
                            CustomerFaceKycActivity.class
                    )));
        }

        View changePassword = findViewById(R.id.btn_change_password);
        if (changePassword != null) {
            changePassword.setOnClickListener(v ->
                    startActivity(new Intent(CustomerProfileActivity.this, ChangePasswordActivity.class)));
        }

        View logout = findViewById(R.id.btn_logout);
        if (logout != null) {
            logout.setOnClickListener(v -> {
                FirebaseUser user = auth.getCurrentUser();
                showLogoutConfirmDialog(user != null ? user.getEmail() : null);
            });
        }

        View notifications = findViewById(R.id.btn_notifications);
        if (notifications != null) {
            notifications.setOnClickListener(v ->
                    Toast.makeText(this, "Thông báo sẽ được bổ sung sau.", Toast.LENGTH_SHORT).show());
        }

        View camera = findViewById(R.id.btn_camera);
        if (camera != null) {
            camera.setOnClickListener(v ->
                    startActivity(new Intent(CustomerProfileActivity.this, CustomerEkycFaceActivity.class)));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadProfile();
    }

    private void loadProfile() {
        FirebaseUser current = auth.getCurrentUser();
        if (current == null || repository == null) return;
        repository.getProfile(current.getUid(), new BankDataRepository.ProfileCallback() {
            @Override
            public void onSuccess(DocumentSnapshot user, DocumentSnapshot kyc) {
                if (isFinishing() || isDestroyed()) return;
                setText(tvName, user.getString("fullName"));
                setText(tvEmail, user.getString("email") != null
                        ? user.getString("email") : current.getEmail());
                setText(tvPhone, user.getString("phone"));
                setText(tvAddress, user.getString("address"));

                String status = kyc != null && kyc.exists() && kyc.getString("kycStatus") != null
                        ? kyc.getString("kycStatus") : user.getString("kycStatus");

                if ("APPROVED".equalsIgnoreCase(status)) {
                    setText(tvKyc, "Đã xác thực eKYC (Officer đã duyệt)");
                    setText(tvSmartOtp, "Đã phê duyệt eKYC • Smart OTP an toàn");
                    setText(tvBiometricStatus, "Sinh trắc học khuôn mặt eKYC đã kích hoạt");
                } else if ("PENDING".equalsIgnoreCase(status) || "PENDING_REVIEW".equalsIgnoreCase(status)) {
                    setText(tvKyc, "eKYC đang chờ Officer xét duyệt");
                    setText(tvSmartOtp, "Đang chờ Officer xét duyệt hồ sơ eKYC");
                    setText(tvBiometricStatus, "Đã gửi ảnh, đang chờ Officer xét duyệt");
                } else if ("REJECTED".equalsIgnoreCase(status)) {
                    setText(tvKyc, "Hồ sơ eKYC bị từ chối");
                    setText(tvSmartOtp, "eKYC bị từ chối. Vui lòng gửi lại");
                    setText(tvBiometricStatus, "Chưa kích hoạt (Hồ sơ bị từ chối)");
                } else {
                    setText(tvKyc, "Chưa xác thực eKYC");
                    setText(tvSmartOtp, "Chưa thực hiện xác thực eKYC khuôn mặt");
                    setText(tvBiometricStatus, "Chưa đăng ký sinh trắc học khuôn mặt");
                }

                String cccd = user.getString("idCardNumber");
                if (cccd == null || cccd.isEmpty()) cccd = user.getString("cccd");
                if (cccd != null && !cccd.isEmpty()) {
                    setText(tvCccd, "CCCD: " + cccd);
                } else if ("APPROVED".equalsIgnoreCase(status)) {
                    setText(tvCccd, "Đã cập nhật dữ liệu CCCD theo eKYC");
                }

                String birthDate = user.getString("birthDate");
                if (birthDate != null && !birthDate.isEmpty()) {
                    setText(tvBirthDate, birthDate);
                } else if ("APPROVED".equalsIgnoreCase(status)) {
                    setText(tvBirthDate, "Đã xác thực ngày sinh theo eKYC");
                }

                setText(tvTierLabel, "Thành viên Vàng TDT Bank");
                setText(tvTierBadge, "Hạng Vàng");

                Object createdAt = user.get("createdAt");
                if (createdAt instanceof Timestamp) {
                    Date date = ((Timestamp) createdAt).toDate();
                    setText(tvMemberSince, "Thành viên từ "
                            + new SimpleDateFormat("MM/yyyy", new Locale("vi", "VN")).format(date));
                } else {
                    setText(tvMemberSince, "Thành viên TDT Bank");
                }
            }

            @Override
            public void onError(String message) {
                if (!isFinishing() && !isDestroyed()) {
                    Toast.makeText(CustomerProfileActivity.this, message, Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    private String kycLabel(String status) {
        if ("APPROVED".equalsIgnoreCase(status)) return "Đã xác thực eKYC";
        if ("PENDING".equalsIgnoreCase(status)) return "eKYC đang chờ duyệt";
        if ("REJECTED".equalsIgnoreCase(status)) return "eKYC chưa được chấp thuận";
        return "Chưa xác thực eKYC";
    }

    private void setText(TextView view, String value) {
        if (view != null) view.setText(value == null || value.trim().isEmpty()
                ? "Chưa cập nhật" : value.trim());
    }
}