package com.example.ck_mobile.ui.customer;

import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import android.text.Editable;
import android.text.TextWatcher;
import com.google.firebase.auth.FirebaseUser;

import androidx.annotation.Nullable;

import com.example.ck_mobile.R;
import com.example.ck_mobile.repository.BankDataRepository;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class CustomerUtilitiesActivity extends BaseSecureActivity {
    private BankDataRepository repository;
    private TextView tvCatalogStatus;
    private TextView tvPendingBills;
    private View promoBanner;
    private View searchEmptyState;
    private EditText searchInput;
    private final int[] searchableTileIds = {
            R.id.utility_electric, R.id.utility_water, R.id.utility_phone,
            R.id.utility_internet, R.id.utility_flight, R.id.utility_hotel,
            R.id.utility_movie, R.id.utility_shopping, R.id.utility_gift,
            R.id.utility_insurance, R.id.utility_tuition, R.id.utility_tv
    };
    private final Map<Integer, Boolean> availableTiles = new HashMap<>();

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_CUSTOMER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_utilities_hub);
        repository = new BankDataRepository();
        tvCatalogStatus = findViewById(R.id.tv_service_catalog_status);
        tvPendingBills = findViewById(R.id.tv_pending_bills_value);
        promoBanner = findViewById(R.id.card_promo_banner);
        searchEmptyState = findViewById(R.id.search_empty_state);
        searchInput = findViewById(R.id.utility_search);
        if (promoBanner != null) promoBanner.setVisibility(View.GONE);
        if (searchEmptyState != null) searchEmptyState.setVisibility(View.GONE);
        if (tvPendingBills != null) tvPendingBills.setText("Đang tải hóa đơn...");
        for (int tileId : searchableTileIds) {
            availableTiles.put(tileId, false);
            View tile = findViewById(tileId);
            if (tile != null) tile.setVisibility(View.GONE);
        }
        CustomerNavigation.bind(this);
        bindBillShortcut(R.id.utility_electric, "ELEC_EVNHCMC");
        bindBillShortcut(R.id.utility_water, "WATER_SAWACO");
        bindBillShortcut(R.id.utility_internet, "BILL_INTERNET");
        bindBillShortcut(R.id.utility_tuition, "BILL_TUITION");
        bindBillShortcut(R.id.utility_tv, "BILL_TV");
        bindCategoryShortcut(R.id.utility_phone, "TOPUP");
        bindCategoryShortcut(R.id.utility_flight, "FLIGHT");
        bindCategoryShortcut(R.id.utility_hotel, "HOTEL");
        bindCategoryShortcut(R.id.utility_movie, "MOVIE");
        bindCategoryShortcut(R.id.utility_shopping, "SHOP");
        bindCategoryShortcut(R.id.utility_gift, "GIFT");
        bindCategoryShortcut(R.id.utility_insurance, "INSURANCE");

        View clearSearch = findViewById(R.id.btn_clear_search);
        if (clearSearch != null && searchInput != null) {
            clearSearch.setOnClickListener(v -> searchInput.setText(""));
        }
        if (searchInput != null) {
            searchInput.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    filterUtilityTiles();
                }
                @Override public void afterTextChanged(Editable s) {}
            });
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (repository != null) {
            loadServiceCatalog();
            loadPendingOrders();
        }
    }

    private void loadServiceCatalog() {
        repository.getActiveServices(new BankDataRepository.CatalogCallback<BankDataRepository.ServiceRecord>() {
            @Override
            public void onSuccess(List<BankDataRepository.ServiceRecord> items) {
                if (isFinishing() || isDestroyed()) return;
                Map<String, BankDataRepository.ServiceRecord> byCode = new HashMap<>();
                for (BankDataRepository.ServiceRecord item : items) {
                    byCode.put(item.providerCode, item);
                }
                bindService(R.id.utility_electric, byCode.get("EVNHCMC"));
                bindService(R.id.utility_water, byCode.get("SAWACO"));
                bindService(R.id.utility_phone, firstCategory(items, "TOPUP"));
                bindService(R.id.utility_internet, byCode.get("TDT_NET"));
                bindService(R.id.utility_flight, firstCategory(items, "FLIGHT"));
                bindService(R.id.utility_hotel, firstCategory(items, "HOTEL"));
                bindService(R.id.utility_movie, firstCategory(items, "MOVIE"));
                bindService(R.id.utility_shopping, firstCategory(items, "SHOP"));
                bindService(R.id.utility_gift, firstCategory(items, "GIFT"));
                bindService(R.id.utility_insurance, firstCategory(items, "INSURANCE"));
                bindService(R.id.utility_tuition, byCode.get("TDT_TUITION"));
                bindService(R.id.utility_tv, byCode.get("TDT_TV"));
                if (tvCatalogStatus != null) {
                    tvCatalogStatus.setText("Đang hiển thị " + items.size()
                            + " dịch vụ đang hoạt động từ Firestore.");
                }
            }

            @Override
            public void onError(String message) {
                for (int tileId : searchableTileIds) availableTiles.put(tileId, false);
                filterUtilityTiles();
                if (tvCatalogStatus != null) tvCatalogStatus.setText("Không tải được danh mục dịch vụ.");
                Toast.makeText(CustomerUtilitiesActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void loadPendingOrders() {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) return;
        repository.getPendingOrderCount(user.getUid(), new BankDataRepository.CountCallback() {
            @Override
            public void onSuccess(int count) {
                if (isFinishing() || isDestroyed() || tvPendingBills == null) return;
                tvPendingBills.setText(count == 0
                        ? "Không có hóa đơn chờ thanh toán"
                        : count + " hóa đơn đang chờ thanh toán");
            }

            @Override
            public void onError(String message) {
                if (tvPendingBills != null) tvPendingBills.setText("Không tải được hóa đơn");
                Toast.makeText(CustomerUtilitiesActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void bindBillShortcut(int viewId, String serviceId) {
        View item = findViewById(viewId);
        if (item == null) return;
        item.setOnClickListener(v -> {
            android.content.Intent intent = new android.content.Intent(
                    CustomerUtilitiesActivity.this, UtilityBillPaymentActivity.class);
            intent.putExtra(UtilityBillPaymentActivity.EXTRA_SERVICE_ID, serviceId);
            startActivity(intent);
        });
    }

    private void bindCategoryShortcut(int viewId, String category) {
        View item = findViewById(viewId);
        if (item == null) return;
        item.setOnClickListener(v -> {
            android.content.Intent intent = new android.content.Intent(
                    CustomerUtilitiesActivity.this, UtilityServiceActivity.class);
            intent.putExtra(UtilityServiceActivity.EXTRA_CATEGORY, category);
            startActivity(intent);
        });
    }

    private BankDataRepository.ServiceRecord firstCategory(
            List<BankDataRepository.ServiceRecord> items, String category) {
        for (BankDataRepository.ServiceRecord item : items) {
            if (category.equalsIgnoreCase(item.category)) return item;
        }
        return null;
    }

    private void bindService(int viewId, BankDataRepository.ServiceRecord service) {
        View item = findViewById(viewId);
        if (item == null) return;
        if (service == null) {
            availableTiles.put(viewId, false);
            filterUtilityTiles();
            return;
        }
        availableTiles.put(viewId, true);
        TextView label = findLabel((ViewGroup) item);
        if (label != null) label.setText(service.title);
        item.setContentDescription(service.title + " - " + service.providerName);
        filterUtilityTiles();
    }

    private void filterUtilityTiles() {
        String keyword = searchInput == null || searchInput.getText() == null
                ? "" : searchInput.getText().toString().trim().toLowerCase(java.util.Locale.ROOT);
        int visibleCount = 0;
        for (int tileId : searchableTileIds) {
            View tile = findViewById(tileId);
            if (tile == null) continue;
            boolean available = Boolean.TRUE.equals(availableTiles.get(tileId));
            CharSequence description = tile.getContentDescription();
            String searchableText = description == null ? "" : description.toString().toLowerCase(java.util.Locale.ROOT);
            TextView label = tile instanceof ViewGroup ? findLabel((ViewGroup) tile) : null;
            if (label != null && label.getText() != null) {
                searchableText += " " + label.getText().toString().toLowerCase(java.util.Locale.ROOT);
            }
            boolean matches = available && (keyword.isEmpty() || searchableText.contains(keyword));
            tile.setVisibility(matches ? View.VISIBLE : View.GONE);
            if (matches) visibleCount++;
        }
        if (searchEmptyState != null) {
            searchEmptyState.setVisibility(!keyword.isEmpty() && visibleCount == 0
                    ? View.VISIBLE : View.GONE);
        }
    }

    private void hideUnavailable(int viewId, boolean hidden) {
        View item = findViewById(viewId);
        if (item != null && hidden) item.setVisibility(View.GONE);
    }

    private TextView findLabel(ViewGroup group) {
        for (int i = group.getChildCount() - 1; i >= 0; i--) {
            View child = group.getChildAt(i);
            if (child instanceof TextView) return (TextView) child;
            if (child instanceof ViewGroup) {
                TextView found = findLabel((ViewGroup) child);
                if (found != null) return found;
            }
        }
        return null;
    }
}