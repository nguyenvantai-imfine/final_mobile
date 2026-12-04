package com.example.ck_mobile.ui.officer;

import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.example.ck_mobile.R;
import com.example.ck_mobile.repository.BankDataRepository;
import com.example.ck_mobile.repository.InterestRateRepository;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class OfficerInterestRateActivity extends BaseSecureActivity {
    private BankDataRepository repository;
    private InterestRateRepository updateRepository;
    private final Map<Integer, TextView> termViews = new HashMap<>();
    private final Map<Integer, TextView> rateViews = new HashMap<>();
    private final Map<Integer, TextView> statusViews = new HashMap<>();
    private final Map<Integer, BankDataRepository.RateRecord> ratesByTerm = new HashMap<>();

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_OFFICER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_interest_rate_management);
        repository = new BankDataRepository();
        updateRepository = new InterestRateRepository();

        termViews.put(1, findViewById(R.id.tv_rate_term_1));
        termViews.put(3, findViewById(R.id.tv_rate_term_3));
        termViews.put(6, findViewById(R.id.tv_rate_term_6));
        termViews.put(12, findViewById(R.id.tv_rate_term_12));
        rateViews.put(1, findViewById(R.id.tv_rate_value_1));
        rateViews.put(3, findViewById(R.id.tv_rate_value_3));
        rateViews.put(6, findViewById(R.id.tv_rate_value_6));
        rateViews.put(12, findViewById(R.id.tv_rate_value_12));
        statusViews.put(1, findViewById(R.id.tv_rate_status_1));
        statusViews.put(3, findViewById(R.id.tv_rate_status_3));
        statusViews.put(6, findViewById(R.id.tv_rate_status_6));
        statusViews.put(12, findViewById(R.id.tv_rate_status_12));

        TextView dataSource = findViewById(R.id.tv_rate_data_source);
        if (dataSource != null) dataSource.setText("Firestore");
        TextView dataSourceLabel = findViewById(R.id.tv_rate_data_source_label);
        if (dataSourceLabel != null) dataSourceLabel.setText("Nguồn dữ liệu:");
        TextView effectiveSubtitle = findViewById(R.id.tv_rate_effective_subtitle);
        if (effectiveSubtitle != null) effectiveSubtitle.setText("Đang tải ngày hiệu lực...");

        for (int id : new int[]{R.id.tv_rate_product_1, R.id.tv_rate_product_3,
                R.id.tv_rate_product_6, R.id.tv_rate_product_12}) {
            TextView product = findViewById(id);
            if (product != null) product.setText("Sản phẩm tiết kiệm");
        }

        View editForm = findViewById(R.id.card_rate_edit_form);
        if (editForm != null) editForm.setVisibility(View.GONE);

        for (TextView view : termViews.values()) {
            if (view != null) view.setText("Đang tải...");
        }
        for (TextView view : rateViews.values()) {
            if (view != null) view.setText("—");
        }
        for (TextView view : statusViews.values()) {
            if (view != null) view.setText("Đang tải...");
        }

        bindEditAction(1, R.id.btn_rate_edit_1);
        bindEditAction(3, R.id.btn_rate_edit_3);
        bindEditAction(6, R.id.btn_rate_edit_6);
        bindEditAction(12, R.id.btn_rate_edit_12);

        OfficerNavigation.bind(this);

        View notifications = findViewById(R.id.btn_notifications);
        if (notifications != null) notifications.setOnClickListener(v ->
                AuthSessionHelper.showDevelopingToast(this));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (repository != null) loadRates();
    }

    private void bindEditAction(int termMonths, int viewId) {
        View edit = findViewById(viewId);
        if (edit != null) {
            edit.setOnClickListener(v -> showEditRateDialog(termMonths));
        }
    }

    private void loadRates() {
        repository.getActiveRates(new BankDataRepository.RatesCallback() {
            @Override
            public void onSuccess(List<BankDataRepository.RateRecord> rates) {
                if (isFinishing() || isDestroyed()) return;
                ratesByTerm.clear();

                TextView effectiveSubtitle = findViewById(R.id.tv_rate_effective_subtitle);
                String effectiveDate = rates == null || rates.isEmpty()
                        ? "Chưa có ngày hiệu lực" : rates.get(0).effectiveFrom;
                if (effectiveSubtitle != null) {
                    effectiveSubtitle.setText("Hiệu lực từ " + effectiveDate);
                }

                for (BankDataRepository.RateRecord rate : rates) {
                    if (rate != null) ratesByTerm.put(rate.termMonths, rate);
                }

                for (Integer term : termViews.keySet()) {
                    TextView termView = termViews.get(term);
                    TextView rateView = rateViews.get(term);
                    TextView statusView = statusViews.get(term);
                    BankDataRepository.RateRecord matched = ratesByTerm.get(term);

                    if (matched == null) {
                        if (termView != null) termView.setText(term + " tháng • Chưa cấu hình");
                        if (rateView != null) rateView.setText("—");
                        if (statusView != null) statusView.setText("Chưa cấu hình");
                        setEditEnabled(term, false);
                    } else {
                        if (termView != null) termView.setText(term + " tháng");
                        if (rateView != null) {
                            rateView.setText(String.format(Locale.US, "%.2f%%", matched.annualRatePercent));
                        }
                        if (statusView != null) statusView.setText("Đang áp dụng");
                        setEditEnabled(term, true);
                    }
                }
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                for (TextView view : termViews.values()) {
                    if (view != null) view.setText("Không tải được");
                }
                for (TextView view : rateViews.values()) {
                    if (view != null) view.setText("—");
                }
                for (TextView view : statusViews.values()) {
                    if (view != null) view.setText("Không tải được");
                }
                TextView effectiveSubtitle = findViewById(R.id.tv_rate_effective_subtitle);
                if (effectiveSubtitle != null) effectiveSubtitle.setText("Không tải được ngày hiệu lực");
                Toast.makeText(OfficerInterestRateActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void setEditEnabled(int termMonths, boolean enabled) {
        int viewId;
        switch (termMonths) {
            case 1: viewId = R.id.btn_rate_edit_1; break;
            case 3: viewId = R.id.btn_rate_edit_3; break;
            case 6: viewId = R.id.btn_rate_edit_6; break;
            case 12: viewId = R.id.btn_rate_edit_12; break;
            default: return;
        }
        View view = findViewById(viewId);
        if (view != null) {
            view.setEnabled(enabled);
            view.setAlpha(enabled ? 1f : 0.45f);
        }
    }

    private void showEditRateDialog(int termMonths) {
        BankDataRepository.RateRecord rate = ratesByTerm.get(termMonths);
        if (rate == null) {
            Toast.makeText(this, "Kỳ hạn này chưa có cấu hình lãi suất.", Toast.LENGTH_SHORT).show();
            return;
        }

        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int sidePadding = dp(20);
        form.setPadding(sidePadding, dp(8), sidePadding, 0);

        TextView current = new TextView(this);
        current.setText("Lãi suất hiện tại: "
                + String.format(Locale.US, "%.2f%%/năm", rate.annualRatePercent));
        current.setTextSize(14);
        form.addView(current);

        EditText rateInput = new EditText(this);
        rateInput.setSingleLine(true);
        rateInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        rateInput.setHint("Lãi suất mới (%/năm), ví dụ 5.80");
        rateInput.setText(String.format(Locale.US, "%.2f", rate.annualRatePercent));
        rateInput.setSelection(rateInput.getText().length());
        LinearLayout.LayoutParams rateParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rateParams.topMargin = dp(12);
        form.addView(rateInput, rateParams);

        EditText reasonInput = new EditText(this);
        reasonInput.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
        reasonInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        reasonInput.setMinLines(2);
        reasonInput.setMaxLines(4);
        reasonInput.setHint("Lý do điều chỉnh (bắt buộc, 5–200 ký tự)");
        LinearLayout.LayoutParams reasonParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        reasonParams.topMargin = dp(8);
        form.addView(reasonInput, reasonParams);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Điều chỉnh lãi suất • " + termMonths + " tháng")
                .setView(form)
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Tiếp tục", null)
                .create();

        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String rawRate = rateInput.getText().toString().trim().replace(',', '.');
                    String reason = reasonInput.getText().toString().trim();
                    double percent;
                    try {
                        percent = Double.parseDouble(rawRate);
                    } catch (NumberFormatException error) {
                        rateInput.setError("Nhập lãi suất hợp lệ.");
                        return;
                    }

                    if (Double.isNaN(percent) || Double.isInfinite(percent)
                            || percent < 0.01 || percent > 30.00) {
                        rateInput.setError("Chỉ chấp nhận từ 0,01% đến 30,00%/năm.");
                        return;
                    }
                    if (reason.length() < 5 || reason.length() > 200) {
                        reasonInput.setError("Lý do cần từ 5 đến 200 ký tự.");
                        return;
                    }

                    int newRateBps = (int) Math.round(percent * 100.0);
                    if (newRateBps == Math.round(rate.annualRatePercent * 100.0)) {
                        rateInput.setError("Lãi suất mới phải khác mức hiện tại.");
                        return;
                    }

                    dialog.dismiss();
                    new AlertDialog.Builder(this)
                            .setTitle("Xác nhận thay đổi lãi suất")
                            .setMessage("Kỳ hạn: " + termMonths + " tháng"
                                    + "\nHiện tại: " + String.format(Locale.US, "%.2f%%", rate.annualRatePercent)
                                    + "\nMức mới: " + String.format(Locale.US, "%.2f%%", newRateBps / 100.0)
                                    + "\nLý do: " + reason
                                    + "\n\nLãi suất sẽ được cập nhật và ghi audit log trong cùng một giao dịch.")
                            .setNegativeButton("Quay lại", null)
                            .setPositiveButton("Xác nhận cập nhật", (confirmDialog, which) ->
                                    saveRate(rate.id, newRateBps, reason))
                            .show();
                }));
        dialog.show();
    }

    private void saveRate(String rateId, int newRateBps, String reason) {
        updateRepository.updateSavingRate(rateId, newRateBps, reason,
                new InterestRateRepository.UpdateCallback() {
                    @Override
                    public void onSuccess(String auditLogId) {
                        if (isFinishing() || isDestroyed()) return;
                        Toast.makeText(OfficerInterestRateActivity.this,
                                "Đã cập nhật lãi suất. Audit ID: " + auditLogId,
                                Toast.LENGTH_LONG).show();
                        loadRates();
                    }

                    @Override
                    public void onError(String message) {
                        if (isFinishing() || isDestroyed()) return;
                        Toast.makeText(OfficerInterestRateActivity.this, message, Toast.LENGTH_LONG).show();
                    }
                });
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
