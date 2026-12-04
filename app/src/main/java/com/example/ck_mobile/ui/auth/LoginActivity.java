package com.example.ck_mobile.ui.auth;

import android.os.Bundle;
import android.os.CountDownTimer;
import android.content.SharedPreferences;
import android.text.TextUtils;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import android.content.Intent;
import android.app.AlertDialog;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.example.ck_mobile.R;
import com.example.ck_mobile.ui.customer.CustomerBranchMapActivity;
import com.example.ck_mobile.ui.customer.CustomerEkycFaceActivity;
import com.example.ck_mobile.ui.customer.CustomerMainActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.example.ck_mobile.utils.LoginLockoutState;
import com.example.ck_mobile.utils.SessionManager;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseAuthInvalidUserException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;

import java.util.Locale;

public class LoginActivity extends AppCompatActivity {

    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final long LOCKOUT_DURATION_MS = 30_000L;
    private static final String PREF_LOGIN_LOCKOUT = "tdt_login_lockout_prefs";
    private static final String KEY_FAILED_ATTEMPTS = "failed_attempts";
    private static final String KEY_LOCKED_UNTIL = "locked_until_epoch_ms";

    private EditText etEmail;
    private EditText etPassword;
    private Button btnLoginSubmit;
    private CheckBox cbRemember;

    private View boxInputEmail;
    private View boxInputPassword;
    private TextView tvEmailErrorBadge;
    private TextView tvEmailLockedBadge;
    private TextView tvPasswordLockedBadge;

    private View cardLoginErrorBanner;
    private TextView tvLoginErrorMessage;

    private View cardLockoutAlert;
    private TextView tvLockoutAttemptsBadge;
    private TextView tvLockoutDescription;
    private LinearLayout layoutLockoutCountdown;
    private Button btnCountdownLock;
    private LinearProgressIndicator progressLockCountdown;
    private View layoutHeaderGreetingDefault;
    private View layoutHeaderGreetingLocked;

    private FirebaseAuth auth;
    private FirebaseFirestore db;

    private boolean isRequestInFlight = false;
    private boolean isTemporarilyLocked = false;
    private int failedAttempts = 0;
    private CountDownTimer lockCountDownTimer;
    private SharedPreferences loginLockoutPrefs;
    private LoginLockoutState lockoutState;

    private final ActivityResultLauncher<Intent> ekycFaceLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    boolean passed = result.getData().getBooleanExtra(
                            CustomerEkycFaceActivity.EXTRA_FACE_CHALLENGE_PASSED, false);
                    if (passed) {
                        Toast.makeText(this, "Xác thực eKYC khuôn mặt thành công!", Toast.LENGTH_SHORT).show();

                        SharedPreferences rememberPrefs = getSharedPreferences("tdt_remembered_biometric_prefs", MODE_PRIVATE);
                        String activeEmail = rememberPrefs.getString("active_biometric_email", "");
                        String activePassword = rememberPrefs.getString("active_biometric_password", "");
                        String activeUid = rememberPrefs.getString("active_biometric_uid", "");

                        if (auth.getCurrentUser() == null && !activeEmail.isEmpty() && !activePassword.isEmpty()) {
                            setLoading(true);
                            auth.signInWithEmailAndPassword(activeEmail, activePassword)
                                    .addOnSuccessListener(authResult -> {
                                        setLoading(false);
                                        FirebaseUser user = authResult.getUser();
                                        String uidToUse = (user != null) ? user.getUid() : activeUid;
                                        SessionManager.getInstance(this).startSession(uidToUse);
                                        if (uidToUse != null && !uidToUse.trim().isEmpty()) {
                                            fetchUserProfileAndRoute(uidToUse, activeEmail, activePassword);
                                        } else {
                                            AuthSessionHelper.navigateByRole(this, AuthSessionHelper.ROLE_CUSTOMER);
                                            finish();
                                        }
                                    })
                                    .addOnFailureListener(e -> {
                                        setLoading(false);
                                        showBannerError("Không thể xác thực Firebase Auth: " + e.getMessage());
                                    });
                        } else if (auth.getCurrentUser() != null) {
                            String uidToUse = auth.getCurrentUser().getUid();
                            SessionManager.getInstance(this).startSession(uidToUse);
                            fetchUserProfileAndRoute(uidToUse, activeEmail, activePassword);
                        } else {
                            showBannerError("Không xác định được phiên đăng nhập. Vui lòng đăng nhập bằng mật khẩu.");
                        }
                    }
                }
            });

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);
        AuthSessionHelper.applySystemBarInsets(findViewById(R.id.scroll_login_root));

        auth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();

        bindViews();
        bindEvents();
        restoreLockoutState();
        String logoutReason = getIntent().getStringExtra(SessionManager.EXTRA_LOGOUT_REASON);
        if (SessionManager.REASON_TIMEOUT.equals(logoutReason)) {
            showBannerError("Phiên làm việc đã hết hạn sau 10 phút. Vui lòng đăng nhập lại.");
        } else if (SessionManager.REASON_TASK_REMOVED.equals(logoutReason)) {
            showBannerError("Phiên đăng nhập đã kết thúc do ứng dụng bị đóng khỏi bộ nhớ tạm.");
        } else if (SessionManager.REASON_PASSWORD_CHANGED.equals(logoutReason)) {
            showBannerError("Mật khẩu đã được thay đổi. Vui lòng đăng nhập bằng mật khẩu mới.");
        } else if (SessionManager.REASON_MANUAL_LOGOUT.equals(logoutReason)) {
            Toast.makeText(this, "Bạn đã đăng xuất thành công.", Toast.LENGTH_SHORT).show();
        }
    }

    private void bindViews() {
        etEmail = findViewById(R.id.et_email);
        etPassword = findViewById(R.id.et_password);
        btnLoginSubmit = findViewById(R.id.btn_login_submit);
        cbRemember = findViewById(R.id.cb_remember);

        boxInputEmail = findViewById(R.id.box_input_email);
        boxInputPassword = findViewById(R.id.box_input_password);
        tvEmailErrorBadge = findViewById(R.id.tv_email_error_badge);
        tvEmailLockedBadge = findViewById(R.id.tv_email_locked_badge);
        tvPasswordLockedBadge = findViewById(R.id.tv_password_locked_badge);

        cardLoginErrorBanner = findViewById(R.id.card_login_error_banner);
        tvLoginErrorMessage = findViewById(R.id.tv_login_error_message);

        cardLockoutAlert = findViewById(R.id.card_lockout_alert);
        tvLockoutAttemptsBadge = findViewById(R.id.tv_lockout_attempts_badge);
        tvLockoutDescription = findViewById(R.id.tv_lockout_description);
        layoutLockoutCountdown = findViewById(R.id.layout_lockout_countdown);
        btnCountdownLock = findViewById(R.id.btn_countdown_lock);
        progressLockCountdown = findViewById(R.id.progress_lock_countdown);
        layoutHeaderGreetingDefault = findViewById(R.id.layout_header_greeting_default);
        layoutHeaderGreetingLocked = findViewById(R.id.layout_header_greeting_locked);
        restoreRememberedIdentifier();
    }

    private void restoreRememberedIdentifier() {
        String remembered = getRememberedIdentifier();
        if (!remembered.isEmpty() && etEmail != null) {
            if (TextUtils.isEmpty(etEmail.getText().toString().trim())) {
                etEmail.setText(remembered);
            }
            if (cbRemember != null) cbRemember.setChecked(true);
        }
    }

    private String getRememberedIdentifier() {
        SharedPreferences rememberPrefs = getSharedPreferences("tdt_remembered_biometric_prefs", MODE_PRIVATE);
        return rememberPrefs.getString("remembered_identifier", "");
    }

    private void saveActiveBiometricCredentials(String email, String password, String uid, String kycStatus) {
        if (email == null || email.trim().isEmpty()) return;
        String cleanEmail = email.trim().toLowerCase(Locale.ROOT);
        SharedPreferences.Editor editor = getSharedPreferences("tdt_remembered_biometric_prefs", MODE_PRIVATE).edit();

        String statusStr = (kycStatus != null) ? kycStatus.trim().toUpperCase(Locale.ROOT) : "NOT_REGISTERED";
        boolean isApproved = "APPROVED".equals(statusStr);

        editor.putString("active_biometric_email", cleanEmail);
        editor.putString("active_biometric_uid", uid != null ? uid.trim() : "");
        editor.putString("active_biometric_kyc_status", statusStr);
        editor.putString("remembered_identifier", cleanEmail);

        if (isApproved && password != null && !password.isEmpty()) {
            editor.putString("active_biometric_password", password);
        } else {
            editor.putString("active_biometric_password", "");
        }
        editor.apply();
    }

    private String resolveKycStatus(String... statuses) {
        if (statuses == null) return "NOT_REGISTERED";
        for (String s : statuses) {
            if ("APPROVED".equalsIgnoreCase(s)) return "APPROVED";
        }
        for (String s : statuses) {
            if ("REJECTED".equalsIgnoreCase(s)) return "REJECTED";
        }
        for (String s : statuses) {
            if ("PENDING".equalsIgnoreCase(s) || "PENDING_REVIEW".equalsIgnoreCase(s)) return "PENDING_REVIEW";
        }
        return "NOT_REGISTERED";
    }

    private void bindEvents() {
        btnLoginSubmit.setOnClickListener(v -> attemptLogin());

        View btnBiometric = findViewById(R.id.btn_biometric);
        if (btnBiometric != null) {
            btnBiometric.setOnClickListener(v -> performBiometricEkycLogin());
        }

        View tvOpenEkyc = findViewById(R.id.tv_open_ekyc);
        if (tvOpenEkyc != null) {
            tvOpenEkyc.setOnClickListener(v -> showEkycGuidanceDialog());
        }

        View.OnClickListener devListener = v -> AuthSessionHelper.showDevelopingToast(this);
        int[] devIds = {
                R.id.btn_lang_switch,
                R.id.btn_header_hotline,
                R.id.tv_forgot_password
        };
        for (int id : devIds) {
            View target = findViewById(id);
            if (target != null) {
                target.setOnClickListener(devListener);
            }
        }
    }

    private void attemptLogin() {
        if (isTemporarilyLocked || isRequestInFlight) {
            return;
        }

        AuthSessionHelper.hideKeyboard(this);
        clearErrorState();

        String rawIdentifier = etEmail.getText().toString().trim();
        String password = etPassword.getText().toString();

        // 1. Validate input
        if (TextUtils.isEmpty(rawIdentifier)) {
            showInputError(etEmail, "Vui lòng nhập Email, SĐT hoặc Số tài khoản.");
            return;
        }
        if (TextUtils.isEmpty(password)) {
            showInputError(etPassword, "Vui lòng nhập mật khẩu.");
            return;
        }

        String normalizedPhone = AuthSessionHelper.normalizePhone(rawIdentifier);
        String normalizedAccount = AuthSessionHelper.normalizeAccountNumber(rawIdentifier);

        if (!AuthSessionHelper.isEmail(rawIdentifier)
                && normalizedPhone.isEmpty()
                && normalizedAccount.isEmpty()) {
            showInputError(etEmail, "Định dạng Email, SĐT hoặc Số tài khoản không hợp lệ.");
            return;
        }

        if (password.length() < 6) {
            showInputError(etPassword, "Mật khẩu phải có ít nhất 6 ký tự.");
            return;
        }

        setLoading(true);

        if (AuthSessionHelper.isEmail(rawIdentifier)) {
            signInWithEmail(rawIdentifier.toLowerCase(Locale.ROOT), password);
        } else if (!normalizedPhone.isEmpty()) {
            lookupEmailAndSignIn(
                    "phone_" + normalizedPhone,
                    password,
                    "Số điện thoại chưa được liên kết tài khoản."
            );
        } else {
            lookupEmailAndSignIn(
                    "acc_" + normalizedAccount,
                    password,
                    "Số tài khoản chưa tồn tại trên hệ thống."
            );
        }
    }

    private void lookupEmailAndSignIn(String lookupDocId, String password, String notFoundMsg) {
        db.collection("login_lookup")
                .document(lookupDocId)
                .get()
                .addOnSuccessListener(this, doc -> {
                    if (doc == null || !doc.exists()) {
                        setLoading(false);
                        recordFailedAttempt(notFoundMsg, false);
                        return;
                    }

                    String status = doc.getString("status");
                    if (status != null && AuthSessionHelper.STATUS_LOCKED.equalsIgnoreCase(status.trim())) {
                        setLoading(false);
                        showBannerError("Tài khoản đang bị khóa.");
                        return;
                    }

                    String email = doc.getString("email");
                    if (email == null || email.trim().isEmpty()) {
                        setLoading(false);
                        showBannerError("Không tìm thấy thông tin đăng nhập cho định danh này.");
                        return;
                    }

                    signInWithEmail(email.trim(), password);
                })
                .addOnFailureListener(this, e -> {
                    setLoading(false);
                    Log.e("LoginActivity", "Cloud Firestore login_lookup read failed", e);
                    if (e instanceof FirebaseFirestoreException) {
                        FirebaseFirestoreException firestoreError = (FirebaseFirestoreException) e;
                        if (firestoreError.getCode() == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                            showBannerError(
                                    "Firebase Cloud Firestore từ chối đọc login_lookup. "
                                            + "Kiểm tra Rules trên project ebank-final và document "
                                            + "có isDemo=true, status ACTIVE/LOCKED, email @tdtbank.demo."
                            );
                        } else if (firestoreError.getCode() == FirebaseFirestoreException.Code.UNAVAILABLE
                                || e instanceof FirebaseNetworkException) {
                            showBannerError("Cloud Firestore tạm thời không khả dụng. Vui lòng kiểm tra Internet.");
                        } else {
                            showBannerError("Lỗi Cloud Firestore khi tra cứu đăng nhập: "
                                    + firestoreError.getCode().name());
                        }
                    } else if (e instanceof FirebaseNetworkException) {
                        showBannerError("Không có kết nối mạng. Vui lòng kiểm tra lại Internet.");
                    } else {
                        showBannerError("Không thể tra cứu thông tin đăng nhập. Vui lòng thử lại.");
                    }
                });
    }

    private void signInWithEmail(String email, String password) {
        // 2. signInWithEmailAndPassword
        auth.signInWithEmailAndPassword(email, password)
                .addOnSuccessListener(this, result -> {
                    FirebaseUser user = result.getUser();
                    if (user == null) {
                        setLoading(false);
                        showBannerError("Không thể xác thực phiên đăng nhập.");
                        return;
                    }
                    fetchUserProfileAndRoute(user.getUid(), email, password);
                })
                .addOnFailureListener(this, e -> {
                    setLoading(false);
                    if (e instanceof FirebaseNetworkException) {
                        showBannerError("Lỗi kết nối mạng. Vui lòng thử lại.");
                    } else if (e instanceof FirebaseAuthInvalidUserException
                            && "ERROR_USER_DISABLED".equals(((FirebaseAuthInvalidUserException) e).getErrorCode())) {
                        // Officer locked this customer: Auth account is disabled. Not a wrong-password attempt.
                        showBannerError("Tài khoản của bạn đang bị khóa. Vui lòng liên hệ ngân hàng.");
                    } else if (e instanceof FirebaseAuthInvalidUserException
                            || e instanceof FirebaseAuthInvalidCredentialsException) {
                        recordFailedAttempt("Email hoặc mật khẩu không đúng.", true);
                    } else {
                        recordFailedAttempt("Email hoặc mật khẩu không đúng.", true);
                    }
                });
    }

    private void fetchUserProfileAndRoute(String uid) {
        fetchUserProfileAndRoute(uid, null, null);
    }

    private void fetchUserProfileAndRoute(String uid, @Nullable String email, @Nullable String password) {
        db.collection("users")
                .document(uid)
                .get()
                .addOnSuccessListener(this, (DocumentSnapshot snapshot) -> {
                    // 4. Kiểm tra tồn tại, có role, status không phải LOCKED
                    if (snapshot == null || !snapshot.exists()) {
                        auth.signOut();
                        setLoading(false);
                        showBannerError("Tài khoản chưa được cấp hồ sơ.");
                        return;
                    }

                    String status = snapshot.getString("status");
                    if (status != null && AuthSessionHelper.STATUS_LOCKED.equalsIgnoreCase(status.trim())) {
                        auth.signOut();
                        setLoading(false);
                        showBannerError("Tài khoản của bạn đang bị khóa.");
                        return;
                    }

                    String role = snapshot.getString("role");
                    if (role == null || role.trim().isEmpty()) {
                        auth.signOut();
                        setLoading(false);
                        showBannerError("Hồ sơ chưa được gán vai trò (role).");
                        return;
                    }

                    String normalizedRole = role.trim().toUpperCase(Locale.ROOT);
                    if (!AuthSessionHelper.ROLE_CUSTOMER.equals(normalizedRole)
                            && !AuthSessionHelper.ROLE_OFFICER.equals(normalizedRole)) {
                        auth.signOut();
                        setLoading(false);
                        showBannerError("Vai trò không hợp lệ: " + normalizedRole);
                        return;
                    }

                    String userKycStatus = snapshot.getString("kycStatus");
                    String effectiveEmail = email != null ? email : snapshot.getString("email");

                    db.collection("biometric_faces").document(uid).get()
                            .addOnSuccessListener(this, faceDoc -> {
                                String faceKycStatus = (faceDoc != null && faceDoc.exists()) ? faceDoc.getString("kycStatus") : null;
                                db.collection("kyc").document(uid).get()
                                        .addOnSuccessListener(this, kycDoc -> {
                                            String kycDocStatus = (kycDoc != null && kycDoc.exists()) ? kycDoc.getString("status") : null;
                                            String finalKycStatus = resolveKycStatus(userKycStatus, faceKycStatus, kycDocStatus);

                                            if (effectiveEmail != null && !effectiveEmail.trim().isEmpty() && password != null && !password.isEmpty()) {
                                                saveActiveBiometricCredentials(effectiveEmail, password, uid, finalKycStatus);
                                            }

                                            clearFailedAttemptState();
                                            setLoading(false);
                                            SessionManager.getInstance(this).startSession(uid);
                                            AuthSessionHelper.navigateByRole(this, normalizedRole);
                                        })
                                        .addOnFailureListener(this, e -> {
                                            String finalKycStatus = resolveKycStatus(userKycStatus, faceKycStatus, null);
                                            if (effectiveEmail != null && !effectiveEmail.trim().isEmpty() && password != null && !password.isEmpty()) {
                                                saveActiveBiometricCredentials(effectiveEmail, password, uid, finalKycStatus);
                                            }
                                            clearFailedAttemptState();
                                            setLoading(false);
                                            SessionManager.getInstance(this).startSession(uid);
                                            AuthSessionHelper.navigateByRole(this, normalizedRole);
                                        });
                            })
                            .addOnFailureListener(this, e -> {
                                String finalKycStatus = resolveKycStatus(userKycStatus, null, null);
                                if (effectiveEmail != null && !effectiveEmail.trim().isEmpty() && password != null && !password.isEmpty()) {
                                    saveActiveBiometricCredentials(effectiveEmail, password, uid, finalKycStatus);
                                }
                                clearFailedAttemptState();
                                setLoading(false);
                                SessionManager.getInstance(this).startSession(uid);
                                AuthSessionHelper.navigateByRole(this, normalizedRole);
                            });
                })
                .addOnFailureListener(this, e -> {
                    Log.e("LoginActivity", "Cloud Firestore users/" + uid + " read failed", e);
                    auth.signOut();
                    setLoading(false);
                    if (e instanceof FirebaseFirestoreException) {
                        FirebaseFirestoreException firestoreError = (FirebaseFirestoreException) e;
                        if (firestoreError.getCode() == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                            showBannerError(
                                    "Firebase Cloud Firestore từ chối đọc users/" + uid
                                            + ". Kiểm tra Rules live đã cho phép người dùng đọc hồ sơ của chính UID này."
                            );
                        } else if (firestoreError.getCode() == FirebaseFirestoreException.Code.UNAVAILABLE) {
                            showBannerError("Cloud Firestore không khả dụng. Vui lòng kiểm tra Internet.");
                        } else {
                            showBannerError("Lỗi Cloud Firestore khi tải hồ sơ: "
                                    + firestoreError.getCode().name());
                        }
                    } else if (e instanceof FirebaseNetworkException) {
                        showBannerError("Lỗi kết nối mạng khi đọc hồ sơ.");
                    } else {
                        showBannerError("Không đọc được hồ sơ người dùng.");
                    }
                });
    }

    private void restoreLockoutState() {
        loginLockoutPrefs = getSharedPreferences(PREF_LOGIN_LOCKOUT, MODE_PRIVATE);
        long now = System.currentTimeMillis();
        lockoutState = LoginLockoutState.restore(
                loginLockoutPrefs.getInt(KEY_FAILED_ATTEMPTS, 0),
                loginLockoutPrefs.getLong(KEY_LOCKED_UNTIL, 0L),
                now,
                MAX_FAILED_ATTEMPTS,
                LOCKOUT_DURATION_MS
        );
        failedAttempts = lockoutState.getFailedAttempts();
        persistLockoutState();

        long remainingMs = lockoutState.getRemainingLockMs(now);
        if (remainingMs > 0L) {
            startTemporaryLockout(remainingMs);
        }
    }

    private void persistLockoutState() {
        if (loginLockoutPrefs == null || lockoutState == null) return;
        loginLockoutPrefs.edit()
                .putInt(KEY_FAILED_ATTEMPTS, lockoutState.getFailedAttempts())
                .putLong(KEY_LOCKED_UNTIL, lockoutState.getLockedUntilEpochMs())
                .apply();
    }

    private void clearFailedAttemptState() {
        if (lockoutState != null) lockoutState.reset();
        failedAttempts = 0;
        persistLockoutState();
    }

    private void recordFailedAttempt(String baseMessage, boolean countTowardsLockout) {
        if (!countTowardsLockout) {
            showBannerError(baseMessage);
            return;
        }

        if (lockoutState == null) {
            restoreLockoutState();
        }
        boolean locked = lockoutState.recordFailure(
                System.currentTimeMillis(), MAX_FAILED_ATTEMPTS, LOCKOUT_DURATION_MS);
        failedAttempts = lockoutState.getFailedAttempts();
        persistLockoutState();

        if (locked) {
            startTemporaryLockout(lockoutState.getRemainingLockMs(System.currentTimeMillis()));
            return;
        }

        int remaining = MAX_FAILED_ATTEMPTS - failedAttempts;
        showBannerError(baseMessage + ". Bạn còn " + remaining + " lần thử trước khi tài khoản bị tạm khóa.");
    }

    private void startTemporaryLockout(long remainingMs) {
        isTemporarilyLocked = true;
        btnLoginSubmit.setVisibility(View.GONE);
        layoutLockoutCountdown.setVisibility(View.VISIBLE);
        cardLockoutAlert.setVisibility(View.VISIBLE);
        layoutHeaderGreetingDefault.setVisibility(View.GONE);
        layoutHeaderGreetingLocked.setVisibility(View.VISIBLE);

        if (tvEmailLockedBadge != null) tvEmailLockedBadge.setVisibility(View.VISIBLE);
        if (tvPasswordLockedBadge != null) tvPasswordLockedBadge.setVisibility(View.VISIBLE);
        if (boxInputEmail != null) boxInputEmail.setBackgroundResource(R.drawable.bg_locked_field);
        if (boxInputPassword != null) boxInputPassword.setBackgroundResource(R.drawable.bg_locked_field);

        etEmail.setEnabled(false);
        etPassword.setEnabled(false);

        if (tvLockoutAttemptsBadge != null) {
            tvLockoutAttemptsBadge.setText(failedAttempts + "/" + MAX_FAILED_ATTEMPTS + " lần lỗi");
        }
        if (tvLockoutDescription != null) {
            tvLockoutDescription.setText(
                    "Bạn đã nhập sai thông tin quá " + MAX_FAILED_ATTEMPTS
                            + " lần liên tiếp. Hệ thống tạm thời khóa tính năng đăng nhập trong 30 giây để bảo vệ an toàn tài khoản của bạn."
            );
        }

        long safeRemainingMs = Math.max(1L, remainingMs);
        int initialSecondsLeft = (int) Math.ceil(safeRemainingMs / 1000.0);
        if (progressLockCountdown != null) {
            progressLockCountdown.setMax(30);
            progressLockCountdown.setProgress(initialSecondsLeft);
        }
        if (btnCountdownLock != null) {
            btnCountdownLock.setText(String.format(Locale.US,
                    "Vui lòng thử lại sau 00:%02d", initialSecondsLeft));
        }

        if (lockCountDownTimer != null) {
            lockCountDownTimer.cancel();
        }

        lockCountDownTimer = new CountDownTimer(safeRemainingMs, 1000L) {
            @Override
            public void onTick(long millisUntilFinished) {
                int secondsLeft = (int) Math.ceil(millisUntilFinished / 1000.0);
                if (btnCountdownLock != null) {
                    btnCountdownLock.setText(String.format(Locale.US, "Vui lòng thử lại sau 00:%02d", secondsLeft));
                }
                if (progressLockCountdown != null) {
                    progressLockCountdown.setProgress(secondsLeft);
                }
            }

            @Override
            public void onFinish() {
                endTemporaryLockout();
            }
        }.start();
    }

    private void endTemporaryLockout() {
        isTemporarilyLocked = false;
        clearFailedAttemptState();

        layoutLockoutCountdown.setVisibility(View.GONE);
        cardLockoutAlert.setVisibility(View.GONE);
        layoutHeaderGreetingLocked.setVisibility(View.GONE);
        layoutHeaderGreetingDefault.setVisibility(View.VISIBLE);

        if (tvEmailLockedBadge != null) tvEmailLockedBadge.setVisibility(View.GONE);
        if (tvPasswordLockedBadge != null) tvPasswordLockedBadge.setVisibility(View.GONE);
        if (boxInputEmail != null) boxInputEmail.setBackgroundResource(R.drawable.bg_input_field);
        if (boxInputPassword != null) boxInputPassword.setBackgroundResource(R.drawable.bg_input_field);

        etEmail.setEnabled(true);
        etPassword.setEnabled(true);
        btnLoginSubmit.setVisibility(View.VISIBLE);
        btnLoginSubmit.setEnabled(true);
        clearErrorState();
    }

    private void setLoading(boolean loading) {
        isRequestInFlight = loading;
        if (!isTemporarilyLocked) {
            btnLoginSubmit.setEnabled(!loading);
            btnLoginSubmit.setText(loading ? "Đang đăng nhập..." : "Đăng nhập");
            etEmail.setEnabled(!loading);
            etPassword.setEnabled(!loading);
        }
    }

    private void showInputError(EditText target, String message) {
        target.requestFocus();
        if (target == etEmail) {
            if (boxInputEmail != null) boxInputEmail.setBackgroundResource(R.drawable.bg_input_error);
            if (tvEmailErrorBadge != null) tvEmailErrorBadge.setVisibility(View.VISIBLE);
        } else if (target == etPassword) {
            if (boxInputPassword != null) boxInputPassword.setBackgroundResource(R.drawable.bg_input_error);
        }
        showBannerError(message);
    }

    private void showBannerError(String message) {
        if (cardLoginErrorBanner != null && tvLoginErrorMessage != null) {
            tvLoginErrorMessage.setText(message);
            cardLoginErrorBanner.setVisibility(View.VISIBLE);
        } else {
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
        }
    }

    private void clearErrorState() {
        if (!isTemporarilyLocked) {
            if (boxInputEmail != null) boxInputEmail.setBackgroundResource(R.drawable.bg_input_field);
            if (boxInputPassword != null) boxInputPassword.setBackgroundResource(R.drawable.bg_input_field);
            if (tvEmailErrorBadge != null) tvEmailErrorBadge.setVisibility(View.GONE);
        }
        if (cardLoginErrorBanner != null) {
            cardLoginErrorBanner.setVisibility(View.GONE);
        }
    }

    private void performBiometricEkycLogin() {
        if (isTemporarilyLocked || isRequestInFlight) return;

        SharedPreferences rememberPrefs = getSharedPreferences("tdt_remembered_biometric_prefs", MODE_PRIVATE);
        String activeEmail = rememberPrefs.getString("active_biometric_email", "");
        String activePassword = rememberPrefs.getString("active_biometric_password", "");
        String activeUid = rememberPrefs.getString("active_biometric_uid", "");
        String activeKycStatus = rememberPrefs.getString("active_biometric_kyc_status", "NOT_REGISTERED");

        FirebaseUser currentUser = auth.getCurrentUser();
        if (currentUser != null && currentUser.getEmail() != null) {
            String currentEmail = currentUser.getEmail().trim().toLowerCase(Locale.ROOT);
            if (!currentEmail.equalsIgnoreCase(activeEmail)) {
                showBannerError("Bạn đã chuyển sang tài khoản " + currentEmail + ". Vui lòng đăng nhập bằng mật khẩu để kích hoạt sinh trắc học.");
                return;
            }
            if (!"APPROVED".equalsIgnoreCase(activeKycStatus)) {
                showKycStatusErrorMessage(currentEmail, activeKycStatus);
                return;
            }
            Intent intent = new Intent(this, CustomerEkycFaceActivity.class);
            intent.putExtra(CustomerEkycFaceActivity.EXTRA_PURPOSE, CustomerEkycFaceActivity.PURPOSE_LOGIN);
            intent.putExtra(CustomerEkycFaceActivity.EXTRA_TARGET_CUSTOMER_UID, currentUser.getUid());
            intent.putExtra("target_customer_email", currentEmail);
            ekycFaceLauncher.launch(intent);
            return;
        }

        String rawIdentifier = etEmail.getText().toString().trim();
        if (TextUtils.isEmpty(rawIdentifier)) {
            rawIdentifier = activeEmail;
            if (!activeEmail.isEmpty() && etEmail != null) {
                etEmail.setText(activeEmail);
            }
        }

        if (TextUtils.isEmpty(rawIdentifier)) {
            showBannerError("Vui lòng nhập Email, SĐT hoặc Số tài khoản để đăng nhập sinh trắc học.");
            return;
        }

        setLoading(true);

        if (AuthSessionHelper.isEmail(rawIdentifier)) {
            String targetEmail = rawIdentifier.trim().toLowerCase(Locale.ROOT);
            validateAndLaunchBiometricForTargetEmail(targetEmail, activeEmail, activePassword, activeUid, activeKycStatus);
            return;
        }

        String normalizedPhone = AuthSessionHelper.normalizePhone(rawIdentifier);
        String normalizedAccount = AuthSessionHelper.normalizeAccountNumber(rawIdentifier);
        String lookupId = !normalizedPhone.isEmpty() ? "phone_" + normalizedPhone : "acc_" + normalizedAccount;

        db.collection("login_lookup").document(lookupId).get()
                .addOnSuccessListener(snapshot -> {
                    setLoading(false);
                    if (snapshot == null || !snapshot.exists()) {
                        showBannerError("Không tìm thấy thông tin tài khoản để xác thực sinh trắc học.");
                        return;
                    }
                    String email = snapshot.getString("email");
                    if (email == null || email.trim().isEmpty()) {
                        showBannerError("Định danh chưa được liên kết Email.");
                        return;
                    }

                    String targetEmail = email.trim().toLowerCase(Locale.ROOT);
                    validateAndLaunchBiometricForTargetEmail(targetEmail, activeEmail, activePassword, activeUid, activeKycStatus);
                })
                .addOnFailureListener(e -> {
                    setLoading(false);
                    showBannerError("Không thể tra cứu thông tin sinh trắc học. Vui lòng thử lại.");
                });
    }

    private void validateAndLaunchBiometricForTargetEmail(
            String targetEmail,
            String activeEmail,
            String activePassword,
            String activeUid,
            String activeKycStatus
    ) {
        setLoading(false);

        if (TextUtils.isEmpty(activeEmail) || !targetEmail.equalsIgnoreCase(activeEmail)) {
            showBannerError("Tài khoản " + targetEmail + " chưa kích hoạt sinh trắc học trên thiết bị này hoặc bạn vừa chuyển tài khoản. Vui lòng đăng nhập bằng mật khẩu một lần.");
            return;
        }

        if (!"APPROVED".equalsIgnoreCase(activeKycStatus) || TextUtils.isEmpty(activePassword)) {
            showKycStatusErrorMessage(targetEmail, activeKycStatus);
            return;
        }

        Intent intent = new Intent(this, CustomerEkycFaceActivity.class);
        intent.putExtra(CustomerEkycFaceActivity.EXTRA_PURPOSE, CustomerEkycFaceActivity.PURPOSE_LOGIN);
        if (!activeUid.isEmpty()) {
            intent.putExtra(CustomerEkycFaceActivity.EXTRA_TARGET_CUSTOMER_UID, activeUid);
        }
        intent.putExtra("target_customer_email", targetEmail);
        ekycFaceLauncher.launch(intent);
    }

    private void showKycStatusErrorMessage(String email, String status) {
        String statusUpper = (status != null) ? status.toUpperCase(Locale.ROOT) : "NOT_REGISTERED";
        if ("PENDING".equals(statusUpper) || "PENDING_REVIEW".equals(statusUpper)) {
            showBannerError("Hồ sơ sinh trắc học của tài khoản " + email + " đang chờ duyệt. Không thể đăng nhập bằng sinh trắc học.");
        } else if ("REJECTED".equals(statusUpper)) {
            showBannerError("Hồ sơ sinh trắc học của tài khoản " + email + " đã bị từ chối. Vui lòng đăng nhập bằng mật khẩu để đăng ký lại.");
        } else {
            showBannerError("Tài khoản " + email + " chưa đăng ký hoặc chưa hoàn tất sinh trắc học. Vui lòng đăng nhập bằng mật khẩu.");
        }
    }

    private void lookupAndLaunchEkycFace(String lookupDocId, String password, String notFoundMsg) {
        db.collection("login_lookup").document(lookupDocId).get()
                .addOnSuccessListener(this, doc -> {
                    if (doc == null || !doc.exists()) {
                        setLoading(false);
                        recordFailedAttempt(notFoundMsg, false);
                        return;
                    }

                    String status = doc.getString("status");
                    if (status != null && AuthSessionHelper.STATUS_LOCKED.equalsIgnoreCase(status.trim())) {
                        setLoading(false);
                        showBannerError("Tài khoản đang bị khóa.");
                        return;
                    }

                    String email = doc.getString("email");
                    if (email == null || email.trim().isEmpty()) {
                        setLoading(false);
                        showBannerError("Không tìm thấy thông tin đăng nhập cho định danh này.");
                        return;
                    }

                    signInAndLaunchEkycFace(email.trim(), password);
                })
                .addOnFailureListener(this, e -> {
                    setLoading(false);
                    showBannerError("Không thể tra cứu thông tin đăng nhập: " + e.getMessage());
                });
    }

    private void signInAndLaunchEkycFace(String email, String password) {
        auth.signInWithEmailAndPassword(email, password)
                .addOnSuccessListener(this, result -> {
                    setLoading(false);
                    Intent intent = new Intent(this, CustomerEkycFaceActivity.class);
                    intent.putExtra(CustomerEkycFaceActivity.EXTRA_PURPOSE, CustomerEkycFaceActivity.PURPOSE_LOGIN);
                    ekycFaceLauncher.launch(intent);
                })
                .addOnFailureListener(this, e -> {
                    setLoading(false);
                    if (e instanceof FirebaseAuthInvalidUserException
                            && "ERROR_USER_DISABLED".equals(((FirebaseAuthInvalidUserException) e).getErrorCode())) {
                        showBannerError("Tài khoản của bạn đang bị khóa. Vui lòng liên hệ ngân hàng.");
                    } else if (e instanceof FirebaseAuthInvalidUserException
                            || e instanceof FirebaseAuthInvalidCredentialsException) {
                        recordFailedAttempt("Email hoặc mật khẩu không đúng.", true);
                    } else {
                        showBannerError("Đăng nhập thất bại: " + e.getMessage());
                    }
                });
    }

    private void showEkycGuidanceDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Mở tài khoản bằng eKYC")
                .setMessage("Để mở tài khoản eKYC trực tuyến:\n\n1. Quý khách liên hệ Bank Officer tại chi nhánh gần nhất để mở hồ sơ ban đầu.\n2. Sau khi có thông tin tài khoản, quý khách đăng nhập ứng dụng và thực hiện xác thực sinh trắc học khuôn mặt Face Liveness.\n\nBạn có muốn xem danh sách Chi nhánh TDT Bank gần nhất?")
                .setPositiveButton("Xem chi nhánh", (d, w) -> startActivity(new Intent(this, CustomerBranchMapActivity.class)))
                .setNegativeButton("Đóng", null)
                .show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (lockCountDownTimer != null) {
            lockCountDownTimer.cancel();
        }
    }
}