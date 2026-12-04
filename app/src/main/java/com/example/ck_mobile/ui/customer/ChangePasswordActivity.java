package com.example.ck_mobile.ui.customer;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.method.HideReturnsTransformationMethod;
import android.text.method.PasswordTransformationMethod;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.example.ck_mobile.R;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.example.ck_mobile.utils.PasswordStrengthEvaluator;
import com.example.ck_mobile.utils.SessionManager;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.EmailAuthProvider;
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException;
import com.google.firebase.auth.FirebaseUser;

public class ChangePasswordActivity extends BaseSecureActivity {
    private EditText etCurrent;
    private EditText etNew;
    private EditText etConfirm;
    private MaterialButton btnSubmit;
    private ImageView ivToggleCurrent;
    private ImageView ivToggleNew;
    private ImageView ivToggleConfirm;
    private TextView tvPasswordStrength;
    private TextView tvValidationCount;
    private View[] strengthSegments;
    private View[] ruleCircles;
    private ImageView[] ruleIcons;
    private boolean isSubmitting;

    private final TextWatcher feedbackWatcher = new TextWatcher() {
        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            // No-op.
        }

        @Override
        public void onTextChanged(CharSequence s, int start, int before, int count) {
            updatePasswordFeedback();
        }

        @Override
        public void afterTextChanged(Editable s) {
            // No-op.
        }
    };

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
        ivToggleCurrent = findViewById(R.id.iv_toggle_current);
        ivToggleNew = findViewById(R.id.iv_toggle_new);
        ivToggleConfirm = findViewById(R.id.iv_toggle_confirm);

        tvPasswordStrength = findViewById(R.id.tv_password_strength);
        tvValidationCount = findViewById(R.id.tv_validation_count);

        strengthSegments = new View[] {
                findViewById(R.id.strength_segment_1),
                findViewById(R.id.strength_segment_2),
                findViewById(R.id.strength_segment_3),
                findViewById(R.id.strength_segment_4)
        };
        ruleCircles = new View[] {
                findViewById(R.id.rule_circle_min_length),
                findViewById(R.id.rule_circle_upper_lower),
                findViewById(R.id.rule_circle_number_special),
                findViewById(R.id.rule_circle_different),
                findViewById(R.id.rule_circle_match)
        };
        ruleIcons = new ImageView[] {
                findViewById(R.id.iv_rule_min_length),
                findViewById(R.id.iv_rule_upper_lower),
                findViewById(R.id.iv_rule_number_special),
                findViewById(R.id.iv_rule_different),
                findViewById(R.id.iv_rule_match)
        };

        View back = findViewById(R.id.btn_back);
        if (back != null) back.setOnClickListener(v -> finish());
        btnSubmit.setOnClickListener(v -> changePassword());

        bindPasswordVisibilityToggle(etCurrent, ivToggleCurrent);
        bindPasswordVisibilityToggle(etNew, ivToggleNew);
        bindPasswordVisibilityToggle(etConfirm, ivToggleConfirm);

        etCurrent.addTextChangedListener(feedbackWatcher);
        etNew.addTextChangedListener(feedbackWatcher);
        etConfirm.addTextChangedListener(feedbackWatcher);
        updatePasswordFeedback();
    }

    private void updatePasswordFeedback() {
        if (tvPasswordStrength == null || tvValidationCount == null) return;

        String currentPassword = value(etCurrent);
        String newPassword = value(etNew);
        String confirmation = value(etConfirm);
        PasswordStrengthEvaluator.Evaluation evaluation =
                PasswordStrengthEvaluator.evaluate(newPassword);

        boolean minimumLength = evaluation.hasMinimumLength();
        boolean mixedCase = evaluation.hasUppercase() && evaluation.hasLowercase();
        boolean numberAndSpecial = evaluation.hasDigit() && evaluation.hasSpecialCharacter();
        boolean differentFromCurrent = !currentPassword.isEmpty()
                && !newPassword.isEmpty()
                && !newPassword.equals(currentPassword);
        boolean confirmationMatches = !confirmation.isEmpty()
                && newPassword.equals(confirmation);

        boolean[] ruleResults = {
                minimumLength,
                mixedCase,
                numberAndSpecial,
                differentFromCurrent,
                confirmationMatches
        };

        int passedRules = 0;
        for (int i = 0; i < ruleResults.length; i++) {
            if (ruleResults[i]) passedRules++;
            updateRuleIndicator(i, ruleResults[i]);
        }

        tvValidationCount.setText(getString(R.string.validation_count_format, passedRules));
        int badgeColor = getColor(passedRules == ruleResults.length
                ? R.color.tdt_success_bg : R.color.tdt_neutral_bg);
        tvValidationCount.setBackgroundTintList(ColorStateList.valueOf(badgeColor));
        tvValidationCount.setTextColor(getColor(passedRules == ruleResults.length
                ? R.color.tdt_success : R.color.tdt_text_secondary));

        updateStrengthMeter(newPassword, evaluation.getScore());
        btnSubmit.setEnabled(!isSubmitting
                && !currentPassword.isEmpty()
                && passedRules == ruleResults.length);
    }

    private void updateRuleIndicator(int index, boolean passed) {
        ImageView icon = ruleIcons[index];
        View circle = ruleCircles[index];

        icon.setImageResource(passed
                ? R.drawable.ic_check_circle
                : R.drawable.ic_radio_button_unchecked);
        icon.setColorFilter(getColor(passed
                ? R.color.tdt_success : R.color.tdt_text_secondary));

        circle.setBackgroundTintList(ColorStateList.valueOf(getColor(passed
                ? R.color.tdt_success_bg : R.color.tdt_neutral_bg)));
    }

    private void updateStrengthMeter(String password, int score) {
        boolean empty = password.isEmpty();
        int strengthColor;
        int labelResource;

        if (empty) {
            labelResource = R.string.password_strength_empty;
            strengthColor = R.color.tdt_text_secondary;
        } else if (score <= 1) {
            labelResource = R.string.password_strength_weak;
            strengthColor = R.color.tdt_error_alert;
        } else if (score == 2) {
            labelResource = R.string.password_strength_medium;
            strengthColor = R.color.tdt_warning;
        } else if (score == 3) {
            labelResource = R.string.password_strength_strong;
            strengthColor = R.color.tdt_brand_primary;
        } else {
            labelResource = R.string.strength_very_strong;
            strengthColor = R.color.tdt_success;
        }

        tvPasswordStrength.setText(labelResource);
        tvPasswordStrength.setTextColor(getColor(strengthColor));

        int activeColor = getColor(strengthColor);
        int inactiveColor = getColor(R.color.tdt_neutral_border);
        for (int i = 0; i < strengthSegments.length; i++) {
            boolean active = !empty && i < score;
            strengthSegments[i].setBackgroundTintList(
                    ColorStateList.valueOf(active ? activeColor : inactiveColor));
        }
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
            etNew.setError(getString(R.string.change_password_strength_error));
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
                            Toast.makeText(this,
                                    "Đổi mật khẩu thành công. Vui lòng đăng nhập lại bằng mật khẩu mới.",
                                    Toast.LENGTH_LONG).show();
                            // End the authenticated session and clear the entire protected task stack.
                            SessionManager.getInstance(this)
                                    .logoutAndRedirectToLogin(SessionManager.REASON_PASSWORD_CHANGED);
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

    private void bindPasswordVisibilityToggle(EditText input, ImageView toggle) {
        if (input == null || toggle == null) return;

        toggle.setClickable(true);
        toggle.setFocusable(true);
        toggle.setContentDescription("Hiện mật khẩu");
        toggle.setOnClickListener(v -> togglePasswordVisibility(input, toggle));
    }

    private void togglePasswordVisibility(EditText input, ImageView toggle) {
        boolean currentlyVisible = Boolean.TRUE.equals(toggle.getTag());
        boolean showPassword = !currentlyVisible;
        int selection = input.getSelectionStart();

        input.setTransformationMethod(showPassword
                ? HideReturnsTransformationMethod.getInstance()
                : PasswordTransformationMethod.getInstance());

        if (selection >= 0) {
            int safeSelection = Math.min(selection, input.getText().length());
            input.setSelection(safeSelection);
        }

        toggle.setTag(showPassword);
        toggle.setImageResource(showPassword
                ? R.drawable.ic_visibility_off
                : R.drawable.ic_visibility);
        toggle.setContentDescription(showPassword ? "Ẩn mật khẩu" : "Hiện mật khẩu");
    }

    private boolean isStrongPassword(String password) {
        return PasswordStrengthEvaluator.evaluate(password).isStrong();
    }

    private String value(EditText input) {
        return input.getText() == null ? "" : input.getText().toString();
    }

    private void setSubmitting(boolean submitting) {
        isSubmitting = submitting;
        btnSubmit.setEnabled(!submitting && isFormValid());
        btnSubmit.setText(submitting
                ? "Đang xác thực..."
                : getString(R.string.change_password_submit_button));
    }

    private boolean isFormValid() {
        String newPassword = value(etNew);
        String currentPassword = value(etCurrent);
        String confirmation = value(etConfirm);
        PasswordStrengthEvaluator.Evaluation evaluation =
                PasswordStrengthEvaluator.evaluate(newPassword);

        return evaluation.isStrong()
                && !currentPassword.isEmpty()
                && !newPassword.equals(currentPassword)
                && !confirmation.isEmpty()
                && newPassword.equals(confirmation);
    }
}
