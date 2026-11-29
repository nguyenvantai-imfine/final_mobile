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

        for (TextView view : termViews.values()) {
            if (view != null) view.setText("Đang tải...");
        }
        for (TextView view : rateViews.values()) {
            if (view != null) view.setText("—");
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
                    } else {
                        if (termView != null) termView.setText(term + " tháng");
                        if (rateView != null) rateView.setText(
                                String.format(Locale.US, "%.2f%%", matched.annualRatePercent));
                    }
                }
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                for (TextView view : rateViews.values()) {
                    if (view != null) view.setText("—");
                }
                Toast.makeText(OfficerInterestRateActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }
}