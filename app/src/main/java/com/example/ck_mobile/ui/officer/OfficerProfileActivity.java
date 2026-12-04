package com.example.ck_mobile.ui.officer;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.ck_mobile.R;
import com.example.ck_mobile.repository.BankDataRepository;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class OfficerProfileActivity extends BaseSecureActivity {

    private static final int FILTER_TIME_ALL = 0;
    private static final int FILTER_TIME_TODAY = 1;
    private static final int FILTER_TIME_7DAYS = 2;
    private static final int FILTER_TIME_MONTH = 3;

    private BankDataRepository repository;
    private TextView tvEmployee;
    private TextView tvName;
    private TextView tvRole;
    private TextView tvDepartment;
    private TextView tvShift;
    private TextView tvKpi1;
    private TextView tvKpi2;
    private TextView tvKpi3;
    private LinearLayout auditContainer;
    private View sectionAudit;
    private View sectionProfile;

    private TextView btnFilterToday;
    private TextView btnFilter7Days;
    private TextView btnFilterMonth;
    private View btnFilterAction;

    private int activeTimeFilter = FILTER_TIME_ALL;
    private String selectedActionFilter = "";
    private List<BankDataRepository.AuditRecord> cachedAuditRecords = new ArrayList<>();

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_OFFICER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_audit_log_profile);
        repository = new BankDataRepository();

        tvEmployee = findViewById(R.id.tv_officer_profile_employee);
        tvName = findViewById(R.id.tv_officer_profile_name);
        tvRole = findViewById(R.id.tv_officer_profile_role);
        tvDepartment = findViewById(R.id.tv_officer_profile_department);
        tvShift = findViewById(R.id.tv_officer_profile_shift);
        tvKpi1 = findViewById(R.id.tv_officer_profile_kpi_1);
        tvKpi2 = findViewById(R.id.tv_officer_profile_kpi_2);
        tvKpi3 = findViewById(R.id.tv_officer_profile_kpi_3);
        auditContainer = findViewById(R.id.officer_audit_list_container);
        sectionAudit = findViewById(R.id.section_audit);
        sectionProfile = findViewById(R.id.section_profile);

        btnFilterToday = findViewById(R.id.btn_filter_today);
        btnFilter7Days = findViewById(R.id.btn_filter_7days);
        btnFilterMonth = findViewById(R.id.btn_filter_month);
        btnFilterAction = findViewById(R.id.btn_filter_action);

        setText(tvEmployee, "Đang tải...");
        setText(tvName, "Đang tải...");
        setText(tvRole, "Nhân viên ngân hàng");
        setText(tvDepartment, "Chưa cập nhật bộ phận");
        setText(tvShift, "Chưa có dữ liệu ca làm");
        View shiftBadge = findViewById(R.id.layout_officer_on_shift_badge);
        if (shiftBadge != null) shiftBadge.setVisibility(View.GONE);
        setText(tvKpi1, "—");
        setText(tvKpi2, "—");
        setText(tvKpi3, "—");
        if (auditContainer != null) auditContainer.removeAllViews();

        bindTabs();
        bindFilterEvents();
        OfficerNavigation.bind(this);
        bindActions();
    }

    private void bindFilterEvents() {
        if (btnFilterToday != null) {
            btnFilterToday.setOnClickListener(v -> toggleTimeFilter(FILTER_TIME_TODAY));
        }
        if (btnFilter7Days != null) {
            btnFilter7Days.setOnClickListener(v -> toggleTimeFilter(FILTER_TIME_7DAYS));
        }
        if (btnFilterMonth != null) {
            btnFilterMonth.setOnClickListener(v -> toggleTimeFilter(FILTER_TIME_MONTH));
        }
        if (btnFilterAction != null) {
            btnFilterAction.setOnClickListener(v -> showActionFilterDialog());
        }
    }

    private void toggleTimeFilter(int filterMode) {
        if (activeTimeFilter == filterMode) {
            activeTimeFilter = FILTER_TIME_ALL;
        } else {
            activeTimeFilter = filterMode;
        }
        updateFilterPillStyles();
        applyFiltersAndRender();
    }

    private void updateFilterPillStyles() {
        setPillStyle(btnFilterToday, activeTimeFilter == FILTER_TIME_TODAY);
        setPillStyle(btnFilter7Days, activeTimeFilter == FILTER_TIME_7DAYS);
        setPillStyle(btnFilterMonth, activeTimeFilter == FILTER_TIME_MONTH);
    }

    private void setPillStyle(TextView pill, boolean isSelected) {
        if (pill == null) return;
        if (isSelected) {
            pill.setBackgroundResource(R.drawable.bg_chip_primary_fixed);
            pill.setTextColor(ContextCompat.getColor(this, R.color.tdt_primary));
        } else {
            pill.setBackgroundResource(R.drawable.bg_filter_inactive);
            pill.setTextColor(ContextCompat.getColor(this, R.color.tdt_text_secondary));
        }
    }

    private void showActionFilterDialog() {
        String[] options = {
                "Tất cả hoạt động",
                "Tạo hồ sơ khách hàng (CREATE_CUSTOMER)",
                "Xét duyệt eKYC (APPROVE/REJECT_KYC)",
                "Yêu cầu mở sổ tiết kiệm (SAVING_REQUEST)",
                "Cập nhật lãi suất (UPDATE_RATES)"
        };
        new MaterialAlertDialogBuilder(this)
                .setTitle("Lọc theo loại hoạt động")
                .setItems(options, (dialog, which) -> {
                    switch (which) {
                        case 1: selectedActionFilter = "CREATE_CUSTOMER"; break;
                        case 2: selectedActionFilter = "KYC"; break;
                        case 3: selectedActionFilter = "SAVING"; break;
                        case 4: selectedActionFilter = "RATES"; break;
                        default: selectedActionFilter = ""; break;
                    }
                    applyFiltersAndRender();
                })
                .setNegativeButton("Đóng", null)
                .show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (repository != null) {
            loadProfile();
            loadAuditLogs();
        }
    }

    private void bindTabs() {
        View auditTab = findViewById(R.id.btn_tab_audit);
        View profileTab = findViewById(R.id.btn_tab_profile);
        if (auditTab != null) auditTab.setOnClickListener(v -> showSection(true));
        if (profileTab != null) profileTab.setOnClickListener(v -> showSection(false));
        showSection(true);
    }

    private void showSection(boolean showAudit) {
        if (sectionAudit != null) sectionAudit.setVisibility(showAudit ? View.VISIBLE : View.GONE);
        if (sectionProfile != null) sectionProfile.setVisibility(showAudit ? View.GONE : View.VISIBLE);
    }

    private void bindActions() {
        View logout = findViewById(R.id.btn_officer_logout);
        if (logout != null) {
            logout.setOnClickListener(v -> {
                FirebaseUser user = auth.getCurrentUser();
                showLogoutConfirmDialog(user != null ? user.getEmail() : null);
            });
        }

        View changePassword = findViewById(R.id.btn_change_password);
        if (changePassword != null) changePassword.setOnClickListener(v ->
                AuthSessionHelper.showDevelopingToast(this));
    }

    private void loadProfile() {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) return;
        repository.getProfile(user.getUid(), new BankDataRepository.ProfileCallback() {
            @Override
            public void onSuccess(DocumentSnapshot profile, DocumentSnapshot kyc) {
                if (isFinishing() || isDestroyed()) return;
                String email = profile.getString("email");
                setText(tvEmployee, email == null ? user.getEmail() : "Tài khoản: " + email);
                setText(tvName, profile.getString("fullName"));
                setText(tvRole, "Nhân viên ngân hàng • OFFICER");
                setText(tvDepartment, profile.getString("address") == null
                        ? "Bộ phận: Chưa cập nhật"
                        : "Địa điểm hồ sơ: " + profile.getString("address"));
                setText(tvShift, "Ca làm: Chưa có dữ liệu trong Firestore");
                View shiftBadge = findViewById(R.id.layout_officer_on_shift_badge);
                if (shiftBadge != null) shiftBadge.setVisibility(View.GONE);
            }

            @Override
            public void onError(String message) {
                if (!isFinishing() && !isDestroyed()) {
                    Toast.makeText(OfficerProfileActivity.this, message, Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    private void loadAuditLogs() {
        repository.getRecentAuditLogs(50, new BankDataRepository.AuditCallback() {
            @Override
            public void onSuccess(List<BankDataRepository.AuditRecord> records) {
                if (isFinishing() || isDestroyed()) return;
                cachedAuditRecords = records != null ? records : new ArrayList<>();
                applyFiltersAndRender();
            }

            @Override
            public void onError(String message) {
                if (auditContainer != null) {
                    auditContainer.removeAllViews();
                    addAuditMessage("Không thể tải nhật ký: " + message);
                }
            }
        });
    }

    private void applyFiltersAndRender() {
        if (auditContainer == null) return;
        auditContainer.removeAllViews();

        long now = System.currentTimeMillis();
        long startOfToday = getStartOfDayMillis(now);
        long sevenDaysAgo = now - (7L * 24L * 60L * 60L * 1000L);
        long startOfMonth = getStartOfMonthMillis(now);

        List<BankDataRepository.AuditRecord> filtered = new ArrayList<>();
        for (BankDataRepository.AuditRecord record : cachedAuditRecords) {
            long time = record.timestampMillis;

            // Apply Time Filter
            if (activeTimeFilter == FILTER_TIME_TODAY && time < startOfToday) continue;
            if (activeTimeFilter == FILTER_TIME_7DAYS && time < sevenDaysAgo) continue;
            if (activeTimeFilter == FILTER_TIME_MONTH && time < startOfMonth) continue;

            // Apply Action Filter
            if (!selectedActionFilter.isEmpty() && !matchesAction(record.action, selectedActionFilter)) continue;

            filtered.add(record);
        }

        if (filtered.isEmpty()) {
            addAuditMessage("Không có nhật ký kiểm toán phù hợp với bộ lọc.");
            return;
        }

        for (BankDataRepository.AuditRecord record : filtered) {
            renderAuditCard(record);
        }
    }

    private boolean matchesAction(String recordAction, String filterType) {
        if (recordAction == null) return false;
        String actionUpper = recordAction.toUpperCase(Locale.ROOT);
        if ("CREATE_CUSTOMER".equals(filterType)) return actionUpper.contains("CREATE_CUSTOMER");
        if ("KYC".equals(filterType)) return actionUpper.contains("KYC");
        if ("SAVING".equals(filterType)) return actionUpper.contains("SAVING");
        if ("RATES".equals(filterType)) return actionUpper.contains("RATE") || actionUpper.contains("RATES");
        return true;
    }

    private long getStartOfDayMillis(long now) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(now);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }

    private long getStartOfMonthMillis(long now) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(now);
        cal.set(Calendar.DAY_OF_MONTH, 1);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }

    private void renderAuditCard(BankDataRepository.AuditRecord record) {
        MaterialCardView card = new MaterialCardView(this);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(8);
        card.setLayoutParams(params);
        card.setRadius(dp(10));
        card.setCardElevation(dp(1));
        card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.tdt_surface_container_lowest));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(12), dp(10), dp(12), dp(10));

        TextView title = new TextView(this);
        title.setText(actionLabel(record.action) + " • " + (record.targetType != null ? record.targetType : "SYSTEM"));
        title.setTextColor(ContextCompat.getColor(this, R.color.tdt_text_primary));
        title.setTextSize(14);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        content.addView(title);

        addDetail(content, record.detail);
        if (record.targetId != null && !record.targetId.trim().isEmpty()) {
            addDetail(content, "Mã đối tượng: " + record.targetId);
        }
        addDetail(content, "Thời gian: " + record.createdAt);
        card.addView(content);
        auditContainer.addView(card);
    }

    private String actionLabel(String action) {
        if ("CREATE_CUSTOMER".equalsIgnoreCase(action)) return "Tạo hồ sơ khách hàng";
        if ("APPROVE_KYC".equalsIgnoreCase(action)) return "Phê duyệt eKYC";
        if ("REJECT_KYC".equalsIgnoreCase(action)) return "Từ chối eKYC";
        if ("UPDATE_RATES".equalsIgnoreCase(action)) return "Cập nhật lãi suất";
        if ("OPEN_SAVING_FROM_REQUEST".equalsIgnoreCase(action)) return "Phê duyệt mở sổ tiết kiệm";
        if ("REJECT_SAVING_REQUEST".equalsIgnoreCase(action)) return "Từ chối mở sổ tiết kiệm";
        return action == null ? "Hoạt động hệ thống" : action;
    }

    private void addDetail(LinearLayout parent, String value) {
        TextView text = new TextView(this);
        text.setText(value == null || value.trim().isEmpty() ? "—" : value);
        text.setTextColor(ContextCompat.getColor(this, R.color.tdt_text_secondary));
        text.setTextSize(12);
        text.setPadding(0, dp(3), 0, 0);
        parent.addView(text);
    }

    private void addAuditMessage(String value) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextColor(ContextCompat.getColor(this, R.color.tdt_text_secondary));
        text.setTextSize(13);
        text.setGravity(Gravity.CENTER_VERTICAL);
        text.setPadding(dp(10), dp(16), dp(10), dp(16));
        auditContainer.addView(text);
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void setText(TextView view, String value) {
        if (view != null) view.setText(value == null || value.trim().isEmpty()
                ? "Chưa cập nhật" : value);
    }
}