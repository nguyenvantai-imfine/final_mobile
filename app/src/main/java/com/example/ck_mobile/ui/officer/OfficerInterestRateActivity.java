package com.example.ck_mobile.ui.officer;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.example.ck_mobile.R;
import com.example.ck_mobile.repository.BankDataRepository;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class OfficerInterestRateActivity extends BaseSecureActivity {
    private BankDataRepository repository;
    private final Map<Integer, TextView> termViews = new HashMap<>();
    private final Map<Integer, TextView> rateViews = new HashMap<>();
    private final Map<Integer, TextView> statusViews = new HashMap<>();

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_OFFICER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_interest_rate_management);
        repository = new BankDataRepository();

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
        OfficerNavigation.bind(this);

        View notifications = findViewById(R.id.btn_notifications);
        if (notifications != null) notifications.setOnClickListener(v ->
                AuthSessionHelper.showDevelopingToast(this));
        View submit = findViewById(R.id.btn_submit_rate);
        if (submit != null) submit.setOnClickListener(v ->
                Toast.makeText(this,
                        "Ứng dụng chỉ đọc lãi suất. Thay đổi lãi suất phải được thực hiện qua backend có phân quyền.",
                        Toast.LENGTH_LONG).show());
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (repository != null) loadRates();
    }

    private void loadRates() {
        repository.getActiveRates(new BankDataRepository.RatesCallback() {
            @Override
            public void onSuccess(List<BankDataRepository.RateRecord> rates) {
                if (isFinishing() || isDestroyed()) return;
                TextView effectiveSubtitle = findViewById(R.id.tv_rate_effective_subtitle);
                String effectiveDate = rates == null || rates.isEmpty()
                        ? "Chưa có ngày hiệu lực"
                        : rates.get(0).effectiveFrom;
                if (effectiveSubtitle != null) {
                    effectiveSubtitle.setText("Hiệu lực từ " + effectiveDate);
                }
                for (Integer term : termViews.keySet()) {
                    TextView termView = termViews.get(term);
                    TextView rateView = rateViews.get(term);
                    BankDataRepository.RateRecord matched = null;
                    for (BankDataRepository.RateRecord rate : rates) {
                        if (rate.termMonths == term) {
                            matched = rate;
                            break;
                        }
                    }
                    if (matched == null) {
                        if (termView != null) termView.setText(term + " tháng • Chưa cấu hình");
                        if (rateView != null) rateView.setText("—");
                        TextView statusView = statusViews.get(term);
                        if (statusView != null) statusView.setText("Chưa cấu hình");
                    } else {
                        if (termView != null) termView.setText(term + " tháng");
                        if (rateView != null) rateView.setText(
                                String.format(Locale.US, "%.2f%%", matched.annualRatePercent));
                        TextView statusView = statusViews.get(term);
                        if (statusView != null) statusView.setText("Đang áp dụng");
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
}