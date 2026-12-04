package com.example.ck_mobile.ui.customer;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.example.ck_mobile.R;
import com.example.ck_mobile.model.BankAccount;
import com.example.ck_mobile.repository.AccountRepository;
import com.example.ck_mobile.repository.UtilityCheckoutRepository;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.example.ck_mobile.utils.ShopCartStore;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.firebase.auth.FirebaseUser;

import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Data-driven checkout for non-bill utilities. Each category has its own inputs,
 * while catalog prices and products come from Firestore.
 */
public class UtilityServiceActivity extends BaseSecureActivity {
    public static final String EXTRA_CATEGORY = "utility_service_category";

    private String category;
    private String uid;
    private AccountRepository accountRepository;
    private UtilityCheckoutRepository repository;
    private BankAccount checkingAccount;
    private List<UtilityCheckoutRepository.UtilityItem> catalogItems = new ArrayList<>();
    private UtilityCheckoutRepository.UtilityItem selectedItem;

    private Spinner productSpinner;
    private Spinner providerSpinner;
    private Spinner quantitySpinner;
    private Spinner showtimeSpinner;
    private Spinner flightTimeSpinner;
    private Spinner flightFareSpinner;
    private GridLayout movieSeatGrid;
    private LinearLayout shopProductsContainer;
    private TextView providerLabelView;
    private TextView productLabelView;
    private LinearLayout fieldsContainer;
    private TextView titleView;
    private TextView descriptionView;
    private TextView unitPriceView;
    private TextView unitPriceLabelView;
    private TextView totalView;
    private TextView accountView;
    private TextView balanceView;
    private TextView statusView;
    private MaterialButton payButton;
    private final Map<String, EditText> fields = new HashMap<>();
    private final List<UtilityCheckoutRepository.UtilityItem> visibleCatalogItems = new ArrayList<>();
    private final List<TopUpProviderOption> topUpProviders = new ArrayList<>();
    private final List<String> selectedSeats = new ArrayList<>();
    private String selectedShowtime;
    private String selectedFlightDeparture;
    private String selectedFlightArrival;
    private String selectedFareClass;
    private long selectedFarePriceVnd;
    private boolean loadingCatalog = true;
    private boolean paying;

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_CUSTOMER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        category = normalizeCategory(getIntent().getStringExtra(EXTRA_CATEGORY));
        if (category == null) {
            Toast.makeText(this, "Loại tiện ích không hợp lệ.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        setContentView(R.layout.activity_utility_service);
        titleView = findViewById(R.id.tv_utility_service_title);
        descriptionView = findViewById(R.id.tv_utility_item_description);
        productSpinner = findViewById(R.id.sp_utility_product);
        providerSpinner = findViewById(R.id.sp_utility_provider);
        providerLabelView = findViewById(R.id.tv_utility_provider_label);
        productLabelView = findViewById(R.id.tv_utility_product_label);
        quantitySpinner = findViewById(R.id.sp_utility_quantity);
        fieldsContainer = findViewById(R.id.layout_utility_form_fields);
        unitPriceView = findViewById(R.id.tv_utility_unit_price);
        unitPriceLabelView = findViewById(R.id.tv_utility_unit_price_label);
        totalView = findViewById(R.id.tv_utility_total);
        accountView = findViewById(R.id.tv_utility_source_account);
        balanceView = findViewById(R.id.tv_utility_available_balance);
        statusView = findViewById(R.id.tv_utility_status);
        payButton = findViewById(R.id.btn_utility_pay);

        titleView.setText(categoryTitle(category));
        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
        shopProductsContainer = findViewById(R.id.layout_shop_products);
        payButton.setEnabled(false);
        payButton.setOnClickListener(v -> {
            if ("SHOP".equals(category)) openShoppingCart();
            else confirmPurchase();
        });
        configureCategoryPresentation();

        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            finish();
            return;
        }
        uid = user.getUid();
        accountRepository = new AccountRepository();
        repository = new UtilityCheckoutRepository();

        setupQuantityOptions();
        buildFormFields();
        loadCheckingAccount();
        loadCatalog();
    }

    private void loadCheckingAccount() {
        accountRepository.getCustomerAccounts(uid, new AccountRepository.AccountsCallback() {
            @Override
            public void onSuccess(List<BankAccount> accounts) {
                if (isFinishing() || isDestroyed()) return;
                checkingAccount = null;
                if (accounts != null) {
                    for (BankAccount account : accounts) {
                        if (BankAccount.TYPE_CHECKING.equalsIgnoreCase(account.getAccountType())
                                && "ACTIVE".equalsIgnoreCase(account.getStatus())) {
                            checkingAccount = account;
                            break;
                        }
                    }
                }
                if (checkingAccount == null) {
                    setStatus("Không tìm thấy tài khoản Checking ACTIVE.");
                } else {
                    accountView.setText("Checking •••• " + lastFour(checkingAccount.getAccountNumber()));
                    balanceView.setText(formatVnd((long) checkingAccount.getBalance()));
                    setStatus("Đã tải tài khoản thanh toán.");
                }
                updatePaymentState();
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                setStatus("Không tải được tài khoản thanh toán: " + message);
            }
        });
    }

    private void loadCatalog() {
        loadingCatalog = true;
        updatePaymentState();
        setStatus("Đang tải sản phẩm và giá dịch vụ từ Firestore...");
        repository.loadCatalog(category, new UtilityCheckoutRepository.CatalogCallback() {
            @Override
            public void onSuccess(List<UtilityCheckoutRepository.UtilityItem> items) {
                if (isFinishing() || isDestroyed()) return;
                loadingCatalog = false;
                catalogItems.clear();
                catalogItems.addAll(items);
                if ("TOPUP".equals(category)) {
                    configureTopUpCatalog();
                } else if ("FLIGHT".equals(category) || "HOTEL".equals(category)
                        || "MOVIE".equals(category)) {
                    configureBookingCatalog();
                } else if ("SHOP".equals(category)) {
                    configureShopCatalog();
                } else {
                    bindProductOptions(catalogItems);
                }
                if ("TOPUP".equals(category)) {
                    setStatus("Đã tải " + catalogItems.size() + " mệnh giá từ Firestore.");
                } else if (("FLIGHT".equals(category) || "HOTEL".equals(category)
                        || "MOVIE".equals(category)) && topUpProviders.isEmpty()) {
                    setStatus("Chưa có danh mục đặt chỗ phù hợp. Kiểm tra catalogue và seed dữ liệu.");
                } else if ("SHOP".equals(category) && catalogItems.isEmpty()) {
                    descriptionView.setText("Danh mục mua sắm hiện chưa có sản phẩm hợp lệ.");
                    setStatus("Chưa có sản phẩm SHOP active/demo trong utility_catalog. Hãy chạy shop-catalog:check và shop-catalog:apply.");
                } else {
                    setStatus("Đã tải " + catalogItems.size()
                            + " lựa chọn từ Firestore.");
                }
                updatePaymentState();
            }

            @Override
            public void onError(String message) {
                loadingCatalog = false;
                if ("TOPUP".equals(category) || "FLIGHT".equals(category)
                        || "HOTEL".equals(category) || "MOVIE".equals(category) || "SHOP".equals(category)) {
                    topUpProviders.clear();
                    selectedItem = null;
                    bindProductOptions(new ArrayList<>());
                    descriptionView.setText("Danh mục dịch vụ chưa sẵn sàng. Vui lòng kiểm tra utility_catalog trên Firestore.");
                    setStatus("Không tải được danh mục: " + message);
                } else {
                    setStatus(message);
                }
                updatePaymentState();
                String errorDetail = message == null || message.trim().isEmpty()
                        ? "Không rõ nguyên nhân." : message.trim();
                String toastMessage = "SHOP".equals(category)
                        ? "Không đọc được danh mục SHOP: " + errorDetail
                        : (("TOPUP".equals(category) || "FLIGHT".equals(category)
                                || "HOTEL".equals(category) || "MOVIE".equals(category))
                                ? "Không đọc được danh mục tiện ích: " + errorDetail
                                : errorDetail);
                Toast.makeText(UtilityServiceActivity.this, toastMessage, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void configureCategoryPresentation() {
        boolean isTopUp = "TOPUP".equals(category);
        boolean isFlight = "FLIGHT".equals(category);
        boolean isHotel = "HOTEL".equals(category);
        boolean isMovie = "MOVIE".equals(category);
        boolean isShop = "SHOP".equals(category);
        boolean hasProviderSelector = isTopUp || isFlight || isHotel || isMovie;
        providerLabelView.setVisibility(hasProviderSelector ? View.VISIBLE : View.GONE);
        providerSpinner.setVisibility(hasProviderSelector ? View.VISIBLE : View.GONE);

        if (isShop) {
            providerLabelView.setVisibility(View.GONE);
            providerSpinner.setVisibility(View.GONE);
            productLabelView.setVisibility(View.GONE);
            productSpinner.setVisibility(View.GONE);
            fieldsContainer.setVisibility(View.GONE);
            quantitySpinner.setVisibility(View.GONE);
            findViewById(R.id.tv_utility_quantity_label).setVisibility(View.GONE);
            if (unitPriceLabelView != null) unitPriceLabelView.setVisibility(View.GONE);
            unitPriceView.setVisibility(View.GONE);
            View orderSection = findViewById(R.id.tv_utility_order_section);
            if (orderSection != null) orderSection.setVisibility(View.GONE);
            if (shopProductsContainer != null) shopProductsContainer.setVisibility(View.VISIBLE);
            descriptionView.setText("Chọn sản phẩm cần mua và thêm vào giỏ hàng.");
            payButton.setText("Xem giỏ hàng");
        } else if (isFlight) {
            providerLabelView.setText("Hãng bay");
            productLabelView.setText("Chọn chuyến bay");
            descriptionView.setText("Chọn hãng bay, hành trình, ngày giờ, hạng vé và ghế.");
            if (unitPriceLabelView != null) unitPriceLabelView.setText("Giá theo hạng vé");
            payButton.setText("Tiếp tục đặt vé");
            quantitySpinner.setVisibility(View.GONE);
            findViewById(R.id.tv_utility_quantity_label).setVisibility(View.GONE);
        } else if (isTopUp) {
            providerLabelView.setText("Nhà mạng");
            productLabelView.setText("Mệnh giá nạp");
            descriptionView.setText("Chọn nhà mạng, mệnh giá và nhập số điện thoại nhận tiền.");
            payButton.setText("Nạp tiền");
        } else if (isHotel) {
            providerLabelView.setText("Khách sạn");
            productLabelView.setText("Loại phòng");
            descriptionView.setText("Chọn khách sạn, loại phòng, ngày lưu trú và số khách.");
            if (unitPriceLabelView != null) unitPriceLabelView.setText("Giá mỗi đêm");
            payButton.setText("Đặt phòng");
        } else if (isMovie) {
            providerLabelView.setText("Rạp chiếu");
            productLabelView.setText("Chọn phim");
            descriptionView.setText("Chọn rạp, phim, ngày chiếu, suất chiếu và ghế ngồi.");
            if (unitPriceLabelView != null) unitPriceLabelView.setText("Giá mỗi ghế");
            payButton.setText("Đặt vé");
        }
    }

    private static class TopUpProviderOption {
        final String code;
        final String name;

        TopUpProviderOption(String code, String name) {
            this.code = code;
            this.name = name;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    private void configureTopUpCatalog() {
        topUpProviders.clear();
        for (UtilityCheckoutRepository.UtilityItem item : catalogItems) {
            boolean alreadyAdded = false;
            for (TopUpProviderOption provider : topUpProviders) {
                if (provider.code.equalsIgnoreCase(item.providerCode)) {
                    alreadyAdded = true;
                    break;
                }
            }
            if (!alreadyAdded) {
                topUpProviders.add(new TopUpProviderOption(item.providerCode, item.providerName));
            }
        }

        ArrayAdapter<TopUpProviderOption> adapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, topUpProviders);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        providerSpinner.setAdapter(adapter);
        providerSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view,
                                       int position, long id) {
                if (position >= 0 && position < topUpProviders.size()) {
                    bindTopUpProducts(topUpProviders.get(position).code);
                } else {
                    bindProductOptions(new ArrayList<>());
                }
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {
                selectedItem = null;
                bindProductOptions(new ArrayList<>());
            }
        });
        if (topUpProviders.isEmpty()) {
            selectedItem = null;
            bindProductOptions(new ArrayList<>());
            setStatus("Firestore chưa có nhà mạng TOPUP đang hoạt động.");
        } else {
            providerSpinner.setSelection(0);
            // Bind the first provider explicitly; do not depend on Spinner's initial callback.
            bindTopUpProducts(topUpProviders.get(0).code);
        }
    }

    private void bindTopUpProducts(String providerCode) {
        List<UtilityCheckoutRepository.UtilityItem> providerItems = new ArrayList<>();
        for (UtilityCheckoutRepository.UtilityItem item : catalogItems) {
            if (providerCode.equalsIgnoreCase(item.providerCode)) {
                providerItems.add(item);
            }
        }
        bindProductOptions(providerItems);
    }

    private void configureBookingCatalog() {
        topUpProviders.clear();
        boolean isHotel = "HOTEL".equals(category);
        boolean isMovie = "MOVIE".equals(category);
        boolean isFlight = "FLIGHT".equals(category);
        String groupKey = isHotel ? "hotelName" : isMovie ? "cinemaName" : "providerCode";
        for (UtilityCheckoutRepository.UtilityItem item : catalogItems) {
            String groupName = isFlight ? item.providerCode : catalogDetailString(item, groupKey);
            if (groupName.isEmpty()) continue;

            if (isHotel && (catalogDetailString(item, "roomType").isEmpty()
                    || !(item.details.get("maxGuests") instanceof Number))) continue;
            if (isMovie && (!hasListDetail(item, "showtimes")
                    || !hasListDetail(item, "availableSeats"))) continue;
            if (isFlight && (!(item.details.get("scheduleVersion") instanceof Number)
                    || ((Number) item.details.get("scheduleVersion")).intValue() != 1
                    || !hasListDetail(item, "availableDates")
                    || !hasListDetail(item, "departureTimes")
                    || !hasListDetail(item, "fareClasses")
                    || !hasListDetail(item, "availableSeats"))) continue;

            boolean exists = false;
            for (TopUpProviderOption option : topUpProviders) {
                if (option.code.equalsIgnoreCase(groupName)) {
                    exists = true;
                    break;
                }
            }
            if (!exists) {
                String label = isFlight ? item.providerName : groupName;
                if (isHotel) {
                    String city = catalogDetailString(item, "city");
                    if (!city.isEmpty()) label += " • " + city;
                }
                topUpProviders.add(new TopUpProviderOption(groupName, label));
            }
        }

        ArrayAdapter<TopUpProviderOption> adapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, topUpProviders);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        providerSpinner.setAdapter(adapter);
        providerSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view,
                                       int position, long id) {
                if (position >= 0 && position < topUpProviders.size()) {
                    bindBookingProducts(topUpProviders.get(position).code);
                } else {
                    bindProductOptions(new ArrayList<>());
                }
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {
                selectedItem = null;
                bindProductOptions(new ArrayList<>());
            }
        });

        if (topUpProviders.isEmpty()) {
            selectedItem = null;
            bindProductOptions(new ArrayList<>());
            if (isFlight) setStatus("Chưa có lịch bay. Hãy chạy flight-catalog:dry rồi flight-catalog:apply.");
            else if (isHotel) setStatus("Firestore chưa có khách sạn và loại phòng hợp lệ.");
            else setStatus("Firestore chưa có rạp và lịch chiếu hợp lệ.");
        } else {
            providerSpinner.setSelection(0);
            bindBookingProducts(topUpProviders.get(0).code);
        }
    }

    private void bindBookingProducts(String groupName) {
        List<UtilityCheckoutRepository.UtilityItem> options = new ArrayList<>();
        boolean isHotel = "HOTEL".equals(category);
        boolean isMovie = "MOVIE".equals(category);
        boolean isFlight = "FLIGHT".equals(category);
        String key = isHotel ? "hotelName" : isMovie ? "cinemaName" : "providerCode";
        for (UtilityCheckoutRepository.UtilityItem item : catalogItems) {
            String value = isFlight ? item.providerCode : catalogDetailString(item, key);
            if (!groupName.equalsIgnoreCase(value)) continue;
            if (isHotel) {
                if (!catalogDetailString(item, "roomType").isEmpty()
                        && item.details.get("maxGuests") instanceof Number) options.add(item);
            } else if (isMovie) {
                if (hasListDetail(item, "showtimes")
                        && hasListDetail(item, "availableSeats")) options.add(item);
            } else if (isFlight) {
                if (item.details.get("scheduleVersion") instanceof Number
                        && ((Number) item.details.get("scheduleVersion")).intValue() == 1
                        && hasListDetail(item, "availableDates")
                        && hasListDetail(item, "departureTimes")
                        && hasListDetail(item, "fareClasses")
                        && hasListDetail(item, "availableSeats")) options.add(item);
            }
        }
        bindProductOptions(options);
    }

    private void configureShopCatalog() {
        if (shopProductsContainer != null) {
            shopProductsContainer.setVisibility(View.VISIBLE);
            shopProductsContainer.removeAllViews();
            if (catalogItems.isEmpty()) {
                TextView emptyState = new TextView(this);
                emptyState.setText("Chưa có sản phẩm mua sắm. Hãy kiểm tra utility_catalog trên Firebase bằng lệnh shop-catalog:check, sau đó bổ sung dữ liệu bằng shop-catalog:apply.");
                emptyState.setTextSize(14f);
                emptyState.setTextColor(getColor(R.color.tdt_text_secondary));
                emptyState.setPadding(dp(8), dp(18), dp(8), dp(18));
                shopProductsContainer.addView(emptyState);
            } else {
                for (UtilityCheckoutRepository.UtilityItem item : catalogItems) {
                    shopProductsContainer.addView(createShopProductCard(item));
                }
            }
        }
        updatePaymentState();
    }

    private View createShopProductCard(UtilityCheckoutRepository.UtilityItem item) {
        MaterialCardView card = new MaterialCardView(this);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cardParams.bottomMargin = dp(10);
        card.setLayoutParams(cardParams);
        card.setRadius(dp(14));
        card.setCardElevation(dp(1));
        card.setStrokeWidth(dp(1));
        card.setStrokeColor(getColor(R.color.tdt_neutral_border));
        card.setCardBackgroundColor(getColor(R.color.tdt_neutral_surface));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(14), dp(12), dp(14), dp(12));
        card.addView(content);

        TextView title = new TextView(this);
        title.setText(item.title);
        title.setTextSize(15f);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setTextColor(getColor(R.color.tdt_text_primary));
        content.addView(title);

        TextView provider = new TextView(this);
        provider.setText(item.providerName + (item.description.isEmpty() ? "" : " • " + item.description));
        provider.setTextSize(12f);
        provider.setTextColor(getColor(R.color.tdt_text_secondary));
        LinearLayout.LayoutParams providerParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        providerParams.topMargin = dp(4);
        content.addView(provider, providerParams);

        LinearLayout actionRow = new LinearLayout(this);
        actionRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rowParams.topMargin = dp(10);
        content.addView(actionRow, rowParams);

        TextView price = new TextView(this);
        price.setText(formatVnd(item.priceVnd));
        price.setTextSize(15f);
        price.setTypeface(null, android.graphics.Typeface.BOLD);
        price.setTextColor(getColor(R.color.tdt_brand_primary));
        actionRow.addView(price, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        MaterialButton addButton = new MaterialButton(this);
        addButton.setText("Thêm vào giỏ");
        addButton.setAllCaps(false);
        addButton.setCornerRadius(dp(10));
        actionRow.addView(addButton);
        addButton.setOnClickListener(v -> {
            boolean added = ShopCartStore.add(this, uid, item.id);
            Toast.makeText(this, added ? "Đã thêm vào giỏ hàng." :
                    "Giỏ hàng tối đa 3 mặt hàng khác nhau, mỗi mặt hàng tối đa 5 sản phẩm.",
                    Toast.LENGTH_SHORT).show();
            updatePaymentState();
        });
        return card;
    }

    private void openShoppingCart() {
        startActivity(new Intent(this, ShoppingCartActivity.class));
    }

    private String catalogDetailString(UtilityCheckoutRepository.UtilityItem item, String key) {
        if (item == null || item.details == null) return "";
        Object value = item.details.get(key);
        return value instanceof String ? ((String) value).trim() : "";
    }

    private boolean hasListDetail(UtilityCheckoutRepository.UtilityItem item, String key) {
        return item != null && item.details != null && item.details.get(key) instanceof List
                && !((List<?>) item.details.get(key)).isEmpty();
    }

    private void bindProductOptions(List<UtilityCheckoutRepository.UtilityItem> options) {
        visibleCatalogItems.clear();
        if (options != null) visibleCatalogItems.addAll(options);
        ArrayAdapter<UtilityCheckoutRepository.UtilityItem> adapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, visibleCatalogItems);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        productSpinner.setAdapter(adapter);
        productSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view,
                                       int position, long id) {
                selectedItem = position >= 0 && position < visibleCatalogItems.size()
                        ? visibleCatalogItems.get(position) : null;
                bindSelectedItem();
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {
                selectedItem = null;
                updatePaymentState();
            }
        });
        if (visibleCatalogItems.isEmpty()) {
            selectedItem = null;
            bindSelectedItem();
        } else {
            productSpinner.setSelection(0);
            // Initialize the selected denomination explicitly for the same reason as provider selection.
            selectedItem = visibleCatalogItems.get(0);
            bindSelectedItem();
        }
    }

    private void setupQuantityOptions() {
        int maximum = "FLIGHT".equals(category) ? 4
                : "HOTEL".equals(category) ? 7
                : "SHOP".equals(category) ? 3 : 1;
        List<String> labels = new ArrayList<>();
        for (int i = 1; i <= maximum; i++) {
            if ("FLIGHT".equals(category)) labels.add(i + " hành khách");
            else if ("HOTEL".equals(category)) labels.add(i + " đêm");
            else if ("MOVIE".equals(category)) labels.add(i + " vé");
            else if ("SHOP".equals(category)) labels.add(i + " sản phẩm");
            else labels.add("1");
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        quantitySpinner.setAdapter(adapter);
        boolean showQuantity = maximum > 1 && !"MOVIE".equals(category)
                && !"FLIGHT".equals(category) && !"SHOP".equals(category);
        quantitySpinner.setVisibility(showQuantity ? View.VISIBLE : View.GONE);
        TextView quantityLabel = findViewById(R.id.tv_utility_quantity_label);
        if (quantityLabel != null) {
            quantityLabel.setVisibility(showQuantity ? View.VISIBLE : View.GONE);
            if ("HOTEL".equals(category)) quantityLabel.setText("Số đêm");
            else if ("FLIGHT".equals(category)) quantityLabel.setText("Số hành khách");
            else if ("SHOP".equals(category)) quantityLabel.setText("Số sản phẩm");
            else quantityLabel.setText("Số lượng");
        }
        quantitySpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view,
                                                 int position, long id) {
                updateTotal();
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) { updateTotal(); }
        });
    }

    private void buildFormFields() {
        fieldsContainer.removeAllViews();
        fields.clear();
        switch (category) {
            case "TOPUP":
                addField("Số điện thoại nhận tiền", "Ví dụ: 0912345678",
                        InputType.TYPE_CLASS_NUMBER, "phoneNumber");
                break;
            case "FLIGHT":
                addDatePickerField("Ngày khởi hành", "travelDate");
                addFlightSelectionControls();
                break;
            case "HOTEL":
                addDatePickerField("Ngày nhận phòng", "checkInDate");
                addDatePickerField("Ngày trả phòng", "checkOutDate");
                EditText checkOutInput = fields.get("checkOutDate");
                if (checkOutInput != null) checkOutInput.setEnabled(false);
                addField("Số khách", "Từ 1 đến 6", InputType.TYPE_CLASS_NUMBER, "guestCount");
                quantitySpinner.setVisibility(View.VISIBLE);
                break;
            case "MOVIE":
                addDatePickerField("Ngày xem", "showDate");
                addMovieShowtimeAndSeatControls();
                break;
            case "SHOP":
                // Delivery address is collected once in the shopping-cart checkout screen.
                break;
            case "GIFT":
                addField("Tên người nhận", "Nhập tên người nhận quà", InputType.TYPE_CLASS_TEXT
                        | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, "recipientName");
                addField("Số điện thoại người nhận", "Nhập số điện thoại 10 chữ số",
                        InputType.TYPE_CLASS_PHONE, "recipientPhone");
                break;
            case "INSURANCE":
                addField("Họ tên người được bảo hiểm", "Nhập họ tên", InputType.TYPE_CLASS_TEXT
                        | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, "insuredName");
                addField("Ngày bắt đầu bảo hiểm", "YYYY-MM-DD", InputType.TYPE_CLASS_DATETIME
                        | InputType.TYPE_DATETIME_VARIATION_DATE, "coverageStartDate");
                break;
            default:
                break;
        }
    }

    private void addReadOnlyField(String label, String value) {
        TextView text = new TextView(this);
        text.setText(label + "\n" + value);
        text.setTextSize(13f);
        text.setPadding(0, dp(6), 0, dp(10));
        text.setTextColor(getColor(R.color.tdt_text_secondary));
        fieldsContainer.addView(text);
    }

    private void addField(String label, String hint, int inputType, String key) {
        TextView labelView = new TextView(this);
        labelView.setText(label);
        labelView.setTextSize(13f);
        labelView.setTypeface(null, android.graphics.Typeface.BOLD);
        labelView.setTextColor(getColor(R.color.tdt_text_primary));
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        labelParams.topMargin = dp(10);
        fieldsContainer.addView(labelView, labelParams);

        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint(hint);
        input.setInputType(inputType);
        if ("phoneNumber".equals(key) || "recipientPhone".equals(key)) {
            input.setFilters(new android.text.InputFilter[]{
                    new android.text.InputFilter.LengthFilter(10)
            });
        }
        input.setTextSize(14f);
        input.setPadding(dp(12), dp(10), dp(12), dp(10));
        input.setBackgroundResource(R.drawable.bg_search_bar);
        fieldsContainer.addView(input, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(52)));
        fields.put(key, input);
        input.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                updatePaymentState();
            }
            @Override public void afterTextChanged(android.text.Editable s) {}
        });
    }

    /**
     * Adds a read-only date field that opens Android's native calendar picker.
     * Booking dates are stored in ISO yyyy-MM-dd format for existing validation
     * and Firestore order details.
     */
    private void addDatePickerField(String label, String key) {
        TextView labelView = new TextView(this);
        labelView.setText(label);
        labelView.setTextSize(13f);
        labelView.setTypeface(null, android.graphics.Typeface.BOLD);
        labelView.setTextColor(getColor(R.color.tdt_text_primary));
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        labelParams.topMargin = dp(10);
        fieldsContainer.addView(labelView, labelParams);

        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint("Chạm để chọn ngày");
        input.setInputType(InputType.TYPE_NULL);
        input.setFocusable(false);
        input.setFocusableInTouchMode(false);
        input.setCursorVisible(false);
        input.setTextSize(14f);
        input.setPadding(dp(12), dp(10), dp(12), dp(10));
        input.setBackgroundResource(R.drawable.bg_search_bar);
        fieldsContainer.addView(input, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(52)));
        fields.put(key, input);

        input.setOnClickListener(v -> showDatePicker(key));
    }

    private void showDatePicker(String key) {
        if ("checkOutDate".equals(key) && fieldValue("checkInDate").isEmpty()) {
            Toast.makeText(this, "Vui lòng chọn ngày nhận phòng trước.",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        Calendar minimum = firstAllowedDate(key);
        Calendar initial = (Calendar) minimum.clone();
        Calendar existing = parseIsoCalendar(fieldValue(key));
        if (existing != null && !existing.before(minimum)) {
            initial = existing;
        }

        DatePickerDialog dialog = new DatePickerDialog(
                this,
                (picker, year, month, dayOfMonth) -> {
                    Calendar chosen = Calendar.getInstance();
                    chosen.clear();
                    chosen.set(year, month, dayOfMonth);
                    String selectedDate = formatIsoDate(chosen.getTime());
                    EditText target = fields.get(key);
                    if (target != null) target.setText(selectedDate);

                    if ("checkInDate".equals(key)) {
                        EditText checkOut = fields.get("checkOutDate");
                        if (checkOut != null) {
                            checkOut.setEnabled(true);
                            String currentCheckout = fieldValue("checkOutDate");
                            if (!currentCheckout.isEmpty()
                                    && currentCheckout.compareTo(selectedDate) <= 0) {
                                checkOut.setText("");
                                Toast.makeText(this,
                                        "Ngày trả phòng đã được xóa vì phải sau ngày nhận phòng.",
                                        Toast.LENGTH_LONG).show();
                            }
                        }
                    }
                    updatePaymentState();
                },
                initial.get(Calendar.YEAR),
                initial.get(Calendar.MONTH),
                initial.get(Calendar.DAY_OF_MONTH));
        dialog.getDatePicker().setMinDate(minimum.getTimeInMillis());
        if ("travelDate".equals(key) && selectedItem != null) {
            List<String> dates = stringListDetail("availableDates");
            if (!dates.isEmpty()) {
                dates.sort(String::compareTo);
                Calendar maximum = parseIsoCalendar(dates.get(dates.size() - 1));
                if (maximum != null) dialog.getDatePicker().setMaxDate(maximum.getTimeInMillis());
            }
        }
        dialog.show();
    }

    private Calendar firstAllowedDate(String key) {
        Calendar minimum = Calendar.getInstance();
        setCalendarToStartOfDay(minimum);
        minimum.add(Calendar.DAY_OF_MONTH, 1);

        if ("checkOutDate".equals(key)) {
            Calendar checkIn = parseIsoCalendar(fieldValue("checkInDate"));
            if (checkIn != null) {
                checkIn.add(Calendar.DAY_OF_MONTH, 1);
                if (checkIn.after(minimum)) minimum = checkIn;
            }
        }
        setCalendarToStartOfDay(minimum);
        return minimum;
    }

    private void setCalendarToStartOfDay(Calendar calendar) {
        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
    }

    @Nullable
    private Calendar parseIsoCalendar(String value) {
        if (value == null || value.trim().isEmpty()) return null;
        try {
            SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            format.setLenient(false);
            Date date = format.parse(value.trim());
            if (date == null || !format.format(date).equals(value.trim())) return null;
            Calendar calendar = Calendar.getInstance();
            calendar.setTime(date);
            setCalendarToStartOfDay(calendar);
            return calendar;
        } catch (java.text.ParseException error) {
            return null;
        }
    }

    private String formatIsoDate(Date date) {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(date);
    }

    private void bindSelectedItem() {
        if (selectedItem == null) {
            descriptionView.setText("Không có sản phẩm khả dụng.");
            unitPriceView.setText("—");
            selectedSeats.clear();
            selectedShowtime = null;
            selectedFlightDeparture = null;
            selectedFlightArrival = null;
            selectedFareClass = null;
            selectedFarePriceVnd = 0L;
            if ("MOVIE".equals(category) || "FLIGHT".equals(category)) {
                if (movieSeatGrid != null) movieSeatGrid.removeAllViews();
                if (showtimeSpinner != null) {
                    ArrayAdapter<String> emptyTimes = new ArrayAdapter<>(
                            this, android.R.layout.simple_spinner_item, new ArrayList<>());
                    showtimeSpinner.setAdapter(emptyTimes);
                }
                if (flightTimeSpinner != null) {
                    flightTimeSpinner.setAdapter(new ArrayAdapter<>(
                            this, android.R.layout.simple_spinner_item, new ArrayList<>()));
                }
                if (flightFareSpinner != null) {
                    flightFareSpinner.setAdapter(new ArrayAdapter<>(
                            this, android.R.layout.simple_spinner_item, new ArrayList<>()));
                }
            }
        } else {
            descriptionView.setText(selectedItem.providerName + " • " + selectedItem.description);
            unitPriceView.setText(formatVnd(selectedItem.priceVnd));
            if ("FLIGHT".equals(category)) {
                descriptionView.setText(selectedItem.providerName + " • "
                        + detailString("flightCode") + " • "
                        + detailString("originCity") + " → " + detailString("destinationCity"));
                bindFlightScheduleAndSeats();
            } else if ("HOTEL".equals(category)) {
                descriptionView.setText(detailString("hotelName") + " • "
                        + detailString("roomType") + " • " + detailString("city")
                        + " • Giá mỗi đêm");
            } else if ("MOVIE".equals(category)) {
                descriptionView.setText(detailString("cinemaName") + " • "
                        + detailString("movieTitle") + " • Suất chiếu và ghế chọn bên dưới");
                bindMovieShowtimesAndSeats();
            } else if ("TOPUP".equals(category)) {
                descriptionView.setText("Nhà mạng: " + selectedItem.providerName
                        + " • Nạp tiền trả trước");
            }
        }
        updateTotal();
        updatePaymentState();
    }

    private void updateTotal() {
        if ("SHOP".equals(category)) {
            long cartTotal = 0L;
            int count = 0;
            for (Map.Entry<String, Integer> entry : ShopCartStore.getItems(this, uid).entrySet()) {
                for (UtilityCheckoutRepository.UtilityItem item : catalogItems) {
                    if (item.id.equals(entry.getKey())) {
                        cartTotal += item.priceVnd * entry.getValue();
                        count += entry.getValue();
                        break;
                    }
                }
            }
            totalView.setText(formatVnd(cartTotal));
            payButton.setText("Xem giỏ hàng (" + count + ")");
            payButton.setEnabled(!loadingCatalog && !paying);
            return;
        }

        int quantity = currentQuantity();
        long unitPrice = currentUnitPrice();
        boolean needsSeats = "MOVIE".equals(category) || "FLIGHT".equals(category);
        if (selectedItem == null || (needsSeats && selectedSeats.isEmpty()) || unitPrice <= 0L) {
            totalView.setText("—");
        } else {
            totalView.setText(formatVnd(unitPrice * quantity));
        }

        boolean topUpPhoneValid = !"TOPUP".equals(category)
                || fieldValue("phoneNumber").matches("^0[0-9]{9}$");
        boolean flightDetailsValid = !"FLIGHT".equals(category) || isFlightFormReady();
        boolean hotelDetailsValid = !"HOTEL".equals(category) || isHotelFormReady();
        boolean movieDetailsValid = !"MOVIE".equals(category)
                || (selectedSeats.size() >= 1 && selectedSeats.size() <= 6
                && selectedShowtime != null && isFutureDateField("showDate"));
        boolean valid = !loadingCatalog && !paying && selectedItem != null
                && checkingAccount != null && currentAmount() > 0L
                && currentAmount() < 10000000L && topUpPhoneValid
                && flightDetailsValid && hotelDetailsValid && movieDetailsValid;
        payButton.setEnabled(valid);
    }

    private int currentQuantity() {
        if ("TOPUP".equals(category)) return 1;
        if ("MOVIE".equals(category) || "FLIGHT".equals(category)) return selectedSeats.size();
        if (quantitySpinner == null || quantitySpinner.getSelectedItemPosition() < 0) return 1;
        return quantitySpinner.getSelectedItemPosition() + 1;
    }

    private long currentUnitPrice() {
        if (selectedItem == null) return 0L;
        return "FLIGHT".equals(category) ? selectedFarePriceVnd : selectedItem.priceVnd;
    }

    private Map<String, Object> buildOrderDetails() {
        Map<String, Object> details = new HashMap<>();
        int quantity = currentQuantity();
        switch (category) {
            case "TOPUP": {
                String phone = fieldValue("phoneNumber");
                if (!phone.matches("^0[0-9]{9}$")) {
                    throw new IllegalArgumentException("Số điện thoại phải gồm 10 chữ số và bắt đầu bằng 0.");
                }
                details.put("phoneNumber", phone);
                break;
            }
            case "FLIGHT": {
                String date = fieldValue("travelDate");
                requireFutureDate(date, "Ngày khởi hành");
                List<String> dates = stringListDetail("availableDates");
                if (!dates.contains(date)) {
                    throw new IllegalArgumentException("Ngày khởi hành không có trong lịch bay.");
                }
                if (selectedFlightDeparture == null || selectedFlightArrival == null) {
                    throw new IllegalArgumentException("Vui lòng chọn giờ khởi hành.");
                }
                if (selectedFareClass == null || selectedFarePriceVnd <= 0L) {
                    throw new IllegalArgumentException("Vui lòng chọn hạng vé.");
                }
                List<String> availableSeats = stringListDetail("availableSeats");
                if (quantity < 1 || quantity > 4 || selectedSeats.size() != quantity
                        || !availableSeats.containsAll(selectedSeats)
                        || new java.util.HashSet<>(selectedSeats).size() != selectedSeats.size()) {
                    throw new IllegalArgumentException("Vui lòng chọn từ 1 đến 4 ghế còn trống.");
                }
                details.put("originCity", detailString("originCity"));
                details.put("destinationCity", detailString("destinationCity"));
                details.put("travelDate", date);
                details.put("passengerCount", quantity);
                details.put("flightCode", detailString("flightCode"));
                details.put("departureTime", selectedFlightDeparture);
                details.put("arrivalTime", selectedFlightArrival);
                details.put("fareClass", selectedFareClass);
                details.put("farePriceVnd", selectedFarePriceVnd);
                details.put("seats", new ArrayList<>(selectedSeats));
                break;
            }
            case "HOTEL": {
                String checkIn = fieldValue("checkInDate");
                String checkOut = fieldValue("checkOutDate");
                requireFutureDate(checkIn, "Ngày nhận phòng");
                requireFutureDate(checkOut, "Ngày trả phòng");
                if (checkOut.compareTo(checkIn) <= 0) {
                    throw new IllegalArgumentException("Ngày trả phòng phải sau ngày nhận phòng.");
                }
                long nights = daysBetween(checkIn, checkOut);
                if (nights < 1 || nights > 7 || nights != quantity) {
                    throw new IllegalArgumentException("Số đêm phải từ 1 đến 7 và khớp số đêm đã chọn.");
                }
                int maxGuests = selectedItem.details.get("maxGuests") instanceof Number
                        ? ((Number) selectedItem.details.get("maxGuests")).intValue() : 6;
                int guests = parseBoundedInt(fieldValue("guestCount"), 1,
                        Math.min(6, maxGuests), "Số khách");
                details.put("hotelName", detailString("hotelName"));
                details.put("city", detailString("city"));
                details.put("roomType", detailString("roomType"));
                details.put("checkInDate", checkIn);
                details.put("checkOutDate", checkOut);
                details.put("nightCount", (int) nights);
                details.put("guestCount", guests);
                break;
            }
            case "MOVIE": {
                String date = fieldValue("showDate");
                requireFutureDate(date, "Ngày xem");
                if (selectedShowtime == null || selectedShowtime.trim().isEmpty()) {
                    throw new IllegalArgumentException("Vui lòng chọn suất chiếu.");
                }
                if (selectedSeats.isEmpty() || selectedSeats.size() > 6) {
                    throw new IllegalArgumentException("Vui lòng chọn từ 1 đến 6 ghế.");
                }
                details.put("movieTitle", detailString("movieTitle"));
                details.put("cinemaName", detailString("cinemaName"));
                details.put("showDate", date);
                details.put("showTime", selectedShowtime);
                details.put("seats", new ArrayList<>(selectedSeats));
                break;
            }
            case "SHOP": {
                String address = fieldValue("deliveryAddress");
                if (address.length() < 10 || address.length() > 200) {
                    throw new IllegalArgumentException("Địa chỉ giao hàng phải từ 10 đến 200 ký tự.");
                }
                details.put("productName", detailString("productName"));
                details.put("deliveryAddress", address);
                details.put("quantity", quantity);
                break;
            }
            case "GIFT": {
                String recipientName = fieldValue("recipientName");
                String recipientPhone = fieldValue("recipientPhone");
                if (recipientName.length() < 2 || recipientName.length() > 80) {
                    throw new IllegalArgumentException("Tên người nhận phải từ 2 đến 80 ký tự.");
                }
                if (!recipientPhone.matches("^0[0-9]{9}$")) {
                    throw new IllegalArgumentException("Số điện thoại người nhận phải gồm 10 chữ số.");
                }
                details.put("recipientName", recipientName);
                details.put("recipientPhone", recipientPhone);
                details.put("voucherName", detailString("voucherName"));
                details.put("voucherValue", selectedItem.details.get("voucherValue"));
                break;
            }
            case "INSURANCE": {
                String insuredName = fieldValue("insuredName");
                String startDate = fieldValue("coverageStartDate");
                if (insuredName.length() < 2 || insuredName.length() > 80) {
                    throw new IllegalArgumentException("Họ tên người được bảo hiểm phải từ 2 đến 80 ký tự.");
                }
                requireFutureDate(startDate, "Ngày bắt đầu bảo hiểm");
                details.put("insuredName", insuredName);
                details.put("coverageStartDate", startDate);
                details.put("planName", detailString("planName"));
                details.put("coverageType", detailString("coverageType"));
                break;
            }
            default:
                throw new IllegalArgumentException("Tiện ích chưa được hỗ trợ.");
        }
        return details;
    }

    private void confirmPurchase() {
        if (paying || checkingAccount == null || selectedItem == null || loadingCatalog) return;
        final Map<String, Object> orderDetails;
        try {
            orderDetails = buildOrderDetails();
        } catch (IllegalArgumentException error) {
            Toast.makeText(this, error.getMessage(), Toast.LENGTH_LONG).show();
            return;
        }

        int quantity = currentQuantity();
        long amount = currentAmount();
        if (amount > (long) checkingAccount.getBalance()) {
            Toast.makeText(this, "Số dư khả dụng không đủ để thực hiện giao dịch.", Toast.LENGTH_LONG).show();
            return;
        }
        String summary;
        String dialogTitle;
        String actionLabel;
        if ("FLIGHT".equals(category)) {
            summary = "Hãng bay: " + selectedItem.providerName
                    + "\nChuyến bay: " + orderDetails.get("flightCode")
                    + "\nHành trình: " + orderDetails.get("originCity") + " → " + orderDetails.get("destinationCity")
                    + "\nNgày bay: " + orderDetails.get("travelDate")
                    + "\nGiờ bay: " + orderDetails.get("departureTime") + " – " + orderDetails.get("arrivalTime")
                    + "\nHạng vé: " + fareClassLabel((String) orderDetails.get("fareClass"))
                    + "\nGhế: " + android.text.TextUtils.join(", ", (List<String>) orderDetails.get("seats"))
                    + "\nGiá mỗi vé: " + formatVnd(selectedFarePriceVnd)
                    + "\nTổng thanh toán: " + formatVnd(amount)
                    + "\nNguồn tiền: Checking •••• " + lastFour(checkingAccount.getAccountNumber())
                    + "\n\nVé máy bay được ghi nhận trong hệ thống demo TDT Bank.";
            dialogTitle = "Xác nhận đặt vé máy bay";
            actionLabel = "Xác thực OTP và đặt vé";
        } else if ("HOTEL".equals(category)) {
            summary = "Khách sạn: " + orderDetails.get("hotelName")
                    + "\nLoại phòng: " + orderDetails.get("roomType")
                    + "\nĐịa điểm: " + orderDetails.get("city")
                    + "\nNhận phòng: " + orderDetails.get("checkInDate")
                    + "\nTrả phòng: " + orderDetails.get("checkOutDate")
                    + "\nSố đêm: " + orderDetails.get("nightCount")
                    + "\nSố khách: " + orderDetails.get("guestCount")
                    + "\nGiá mỗi đêm: " + formatVnd(selectedItem.priceVnd)
                    + "\nTổng thanh toán: " + formatVnd(amount)
                    + "\nNguồn tiền: Checking •••• " + lastFour(checkingAccount.getAccountNumber())
                    + "\n\nĐặt phòng mô phỏng trong TDT Bank; chưa gửi đặt chỗ đến khách sạn thật.";
            dialogTitle = "Xác nhận đặt phòng khách sạn";
            actionLabel = "Đặt phòng";
        } else if ("MOVIE".equals(category)) {
            summary = "Rạp: " + orderDetails.get("cinemaName")
                    + "\nPhim: " + orderDetails.get("movieTitle")
                    + "\nNgày chiếu: " + orderDetails.get("showDate")
                    + "\nSuất chiếu: " + orderDetails.get("showTime")
                    + "\nGhế: " + android.text.TextUtils.join(", ", (List<String>) orderDetails.get("seats"))
                    + "\nGiá mỗi ghế: " + formatVnd(selectedItem.priceVnd)
                    + "\nTổng thanh toán: " + formatVnd(amount)
                    + "\nNguồn tiền: Checking •••• " + lastFour(checkingAccount.getAccountNumber())
                    + "\n\nĐặt vé mô phỏng trong TDT Bank; chưa đặt chỗ với rạp chiếu thật.";
            dialogTitle = "Xác nhận đặt vé xem phim";
            actionLabel = "Đặt vé";
        } else if ("TOPUP".equals(category)) {
            summary = "Nhà mạng: " + selectedItem.providerName
                    + "\nSố điện thoại: " + orderDetails.get("phoneNumber")
                    + "\nMệnh giá: " + formatVnd(selectedItem.priceVnd)
                    + "\nTổng thanh toán: " + formatVnd(amount)
                    + "\nNguồn tiền: Checking •••• " + lastFour(checkingAccount.getAccountNumber())
                    + "\n\nKhoản thanh toán được ghi nhận trong TDT Bank; hiện chưa gửi yêu cầu trực tiếp đến nhà mạng.";
            dialogTitle = "Xác nhận nạp tiền điện thoại";
            actionLabel = "Nạp tiền";
        } else {
            summary = "Dịch vụ: " + selectedItem.title
                    + "\nNhà cung cấp: " + selectedItem.providerName
                    + "\nSố lượng: " + quantity
                    + "\nĐơn giá: " + formatVnd(selectedItem.priceVnd)
                    + "\nTổng thanh toán: " + formatVnd(amount)
                    + "\nNguồn tiền: Checking •••• " + lastFour(checkingAccount.getAccountNumber())
                    + "\n\nGiao dịch mô phỏng. Không kết nối nhà cung cấp thật.";
            dialogTitle = "Xác nhận thanh toán tiện ích";
            actionLabel = "Thanh toán";
        }
        new AlertDialog.Builder(this)
                .setTitle(dialogTitle)
                .setMessage(summary)
                .setNegativeButton("Kiểm tra lại", null)
                .setPositiveButton(actionLabel, (dialog, which) -> {
                    if ("TOPUP".equals(category)) launchTopUpOtp(orderDetails);
                    else if ("SHOP".equals(category)) openShoppingCart();
                    else launchBookingOtp(orderDetails);
                })
                .show();
    }

    private void launchTopUpOtp(Map<String, Object> details) {
        if (checkingAccount == null || selectedItem == null || details == null) return;
        String phoneNumber = details.get("phoneNumber") instanceof String
                ? (String) details.get("phoneNumber") : "";
        if (!phoneNumber.matches("^0[0-9]{9}$")) {
            Toast.makeText(this, "Số điện thoại nhận tiền không hợp lệ.", Toast.LENGTH_LONG).show();
            return;
        }

        Intent intent = new Intent(this, CashTransactionOtpActivity.class);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_ACCOUNT_ID, checkingAccount.getAccountId());
        intent.putExtra(CashTransactionOtpActivity.EXTRA_ACCOUNT_NUMBER, checkingAccount.getAccountNumber());
        intent.putExtra(CashTransactionOtpActivity.EXTRA_TYPE, "TOPUP");
        intent.putExtra(CashTransactionOtpActivity.EXTRA_AMOUNT, currentAmount());
        intent.putExtra(CashTransactionOtpActivity.EXTRA_TOPUP_ITEM_ID, selectedItem.id);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_TOPUP_PROVIDER_NAME, selectedItem.providerName);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_TOPUP_PHONE_NUMBER, phoneNumber);
        startActivity(intent);
    }

    private void launchBookingOtp(Map<String, Object> details) {
        if (checkingAccount == null || selectedItem == null || details == null) return;
        Intent intent = new Intent(this, CashTransactionOtpActivity.class);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_ACCOUNT_ID, checkingAccount.getAccountId());
        intent.putExtra(CashTransactionOtpActivity.EXTRA_ACCOUNT_NUMBER, checkingAccount.getAccountNumber());
        intent.putExtra(CashTransactionOtpActivity.EXTRA_TYPE, category);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_AMOUNT, currentAmount());
        intent.putExtra(CashTransactionOtpActivity.EXTRA_UTILITY_ITEM_ID, selectedItem.id);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_UTILITY_PROVIDER_NAME, selectedItem.providerName);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_UTILITY_DETAILS, new HashMap<>(details));
        startActivity(intent);
    }

    private void pay(Map<String, Object> details, int quantity) {
        if (paying || checkingAccount == null || selectedItem == null) return;
        paying = true;
        updatePaymentState();
        setStatus("TOPUP".equals(category)
                ? "Đang xử lý giao dịch nạp tiền..."
                : "Đang ghi nhận đơn hàng, trừ số dư và lưu lịch sử...");
        repository.purchase(uid, checkingAccount.getAccountId(), selectedItem,
                quantity, details, new UtilityCheckoutRepository.PaymentCallback() {
                    @Override
                    public void onSuccess(UtilityCheckoutRepository.PaymentResult result) {
                        if (isFinishing() || isDestroyed()) return;
                        paying = false;
                        Intent intent = new Intent(UtilityServiceActivity.this, TransactionResultActivity.class);
                        intent.putExtra(TransactionResultActivity.EXTRA_STATUS, "SUCCESS");
                        intent.putExtra(TransactionResultActivity.EXTRA_TYPE,
                                "TOPUP".equals(category) ? "TOPUP" : "UTILITY");
                        intent.putExtra(TransactionResultActivity.EXTRA_AMOUNT, result.amount);
                        intent.putExtra(TransactionResultActivity.EXTRA_FEE, 0L);
                        intent.putExtra(TransactionResultActivity.EXTRA_REFERENCE, result.transactionId);
                        intent.putExtra(TransactionResultActivity.EXTRA_TIME,
                                new java.text.SimpleDateFormat("dd/MM/yyyy HH:mm:ss",
                                        new Locale("vi", "VN")).format(new Date()));
                        intent.putExtra(TransactionResultActivity.EXTRA_SENDER_ACCOUNT, result.accountNumber);
                        intent.putExtra(TransactionResultActivity.EXTRA_RECIPIENT_NAME, result.description);
                        intent.putExtra(TransactionResultActivity.EXTRA_DESCRIPTION,
                                result.description + " • Mã đơn: " + result.orderId);
                        intent.putExtra(TransactionResultActivity.EXTRA_BALANCE_AFTER, result.availableBalanceAfter);
                        startActivity(intent);
                        finish();
                    }

                    @Override
                    public void onError(String message) {
                        if (isFinishing() || isDestroyed()) return;
                        paying = false;
                        setStatus(message);
                        updatePaymentState();
                        Toast.makeText(UtilityServiceActivity.this, message, Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void updatePaymentState() {
        updateTotal();
        if (statusView == null || selectedItem == null) return;
        if ("FLIGHT".equals(category)) {
            if (selectedSeats.isEmpty()) {
                setStatus("Chọn ngày bay, giờ bay, hạng vé và từ 1 đến 4 ghế.");
            } else {
                setStatus("Đã chọn " + selectedSeats.size() + " ghế: "
                        + android.text.TextUtils.join(", ", selectedSeats)
                        + " • " + fareClassLabel(selectedFareClass));
            }
        } else if ("MOVIE".equals(category)) {
            setStatus(selectedSeats.isEmpty()
                    ? "Chọn ít nhất một ghế để tính tổng tiền."
                    : "Đã chọn " + selectedSeats.size() + " ghế: "
                    + android.text.TextUtils.join(", ", selectedSeats));
        } else if ("SHOP".equals(category)) {
            setStatus("Đã thêm " + ShopCartStore.getItemCount(this, uid)
                    + " sản phẩm vào giỏ hàng.");
        }
    }

    private long currentAmount() {
        try {
            return Math.multiplyExact(currentUnitPrice(), (long) currentQuantity());
        } catch (ArithmeticException error) {
            return Long.MAX_VALUE;
        }
    }

    private String fareClassLabel(String fareClass) {
        if ("PREMIUM_ECONOMY".equals(fareClass)) return "Phổ thông đặc biệt";
        if ("BUSINESS".equals(fareClass)) return "Thương gia";
        if ("ECONOMY".equals(fareClass)) return "Phổ thông";
        return fareClass == null ? "Chưa chọn" : fareClass;
    }

    private String fieldValue(String key) {
        EditText edit = fields.get(key);
        return edit == null || edit.getText() == null ? "" : edit.getText().toString().trim();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if ("SHOP".equals(category) && uid != null && !loadingCatalog) {
            updatePaymentState();
        }
    }

    private String detailString(String key) {
        if (selectedItem == null) return "";
        Object value = selectedItem.details.get(key);
        return value instanceof String ? ((String) value).trim() : "";
    }

    private void addFlightSelectionControls() {
        addDynamicLabel("Giờ khởi hành");
        flightTimeSpinner = new Spinner(this);
        flightTimeSpinner.setBackgroundResource(R.drawable.bg_search_bar);
        flightTimeSpinner.setPadding(dp(8), 0, dp(8), 0);
        fieldsContainer.addView(flightTimeSpinner, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(52)));
        flightTimeSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view,
                                       int position, long id) {
                Object raw = parent.getItemAtPosition(position);
                selectedFlightDeparture = raw == null ? null : raw.toString();
                selectedFlightArrival = flightArrivalFor(selectedFlightDeparture);
                updatePaymentState();
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {
                selectedFlightDeparture = null;
                selectedFlightArrival = null;
                updatePaymentState();
            }
        });

        addDynamicLabel("Hạng vé");
        flightFareSpinner = new Spinner(this);
        flightFareSpinner.setBackgroundResource(R.drawable.bg_search_bar);
        flightFareSpinner.setPadding(dp(8), 0, dp(8), 0);
        fieldsContainer.addView(flightFareSpinner, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(52)));
        flightFareSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view,
                                       int position, long id) {
                Object raw = parent.getItemAtPosition(position);
                if (raw instanceof FlightFareOption) {
                    FlightFareOption fare = (FlightFareOption) raw;
                    selectedFareClass = fare.code;
                    selectedFarePriceVnd = fare.priceVnd;
                    unitPriceView.setText(formatVnd(fare.priceVnd));
                } else {
                    selectedFareClass = null;
                    selectedFarePriceVnd = 0L;
                }
                updatePaymentState();
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {
                selectedFareClass = null;
                selectedFarePriceVnd = 0L;
                updatePaymentState();
            }
        });

        addDynamicLabel("Chọn ghế (tối đa 4)");
        TextView screen = new TextView(this);
        screen.setText("MÁY BAY");
        screen.setGravity(android.view.Gravity.CENTER);
        screen.setTextSize(11f);
        screen.setTypeface(null, android.graphics.Typeface.BOLD);
        screen.setTextColor(getColor(R.color.tdt_text_secondary));
        fieldsContainer.addView(screen, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(32)));

        movieSeatGrid = new GridLayout(this);
        movieSeatGrid.setColumnCount(6);
        movieSeatGrid.setUseDefaultMargins(false);
        fieldsContainer.addView(movieSeatGrid, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView help = new TextView(this);
        help.setText("Ghế màu hồng: đã chọn • Ghế màu xám: không khả dụng");
        help.setTextSize(11f);
        help.setTextColor(getColor(R.color.tdt_text_secondary));
        help.setPadding(0, dp(6), 0, dp(4));
        fieldsContainer.addView(help);
    }

    private void addDynamicLabel(String value) {
        TextView label = new TextView(this);
        label.setText(value);
        label.setTextSize(13f);
        label.setTypeface(null, android.graphics.Typeface.BOLD);
        label.setTextColor(getColor(R.color.tdt_text_primary));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(10);
        fieldsContainer.addView(label, params);
    }

    private static class FlightFareOption {
        final String code;
        final long priceVnd;

        FlightFareOption(String code, long priceVnd) {
            this.code = code;
            this.priceVnd = priceVnd;
        }

        @Override public String toString() {
            return fareClassLabelStatic(code) + " • "
                    + NumberFormat.getNumberInstance(new Locale("vi", "VN")).format(priceVnd) + " đ";
        }
    }

    private static String fareClassLabelStatic(String fareClass) {
        if ("PREMIUM_ECONOMY".equals(fareClass)) return "Phổ thông đặc biệt";
        if ("BUSINESS".equals(fareClass)) return "Thương gia";
        if ("ECONOMY".equals(fareClass)) return "Phổ thông";
        return fareClass;
    }

    private String flightArrivalFor(String departure) {
        if (selectedItem == null || departure == null) return null;
        Object raw = selectedItem.details.get("arrivalByDeparture");
        if (!(raw instanceof Map)) return null;
        Object arrival = ((Map<?, ?>) raw).get(departure);
        return arrival instanceof String ? (String) arrival : null;
    }

    private void bindFlightScheduleAndSeats() {
        selectedSeats.clear();
        selectedFlightDeparture = null;
        selectedFlightArrival = null;
        selectedFareClass = null;
        selectedFarePriceVnd = 0L;
        if (selectedItem == null) return;

        List<String> departures = stringListDetail("departureTimes");
        departures.sort(String::compareTo);
        ArrayAdapter<String> timeAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, departures);
        timeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        if (flightTimeSpinner != null) {
            flightTimeSpinner.setAdapter(timeAdapter);
            if (!departures.isEmpty()) {
                flightTimeSpinner.setSelection(0);
                selectedFlightDeparture = departures.get(0);
                selectedFlightArrival = flightArrivalFor(selectedFlightDeparture);
            }
        }

        List<FlightFareOption> fares = new ArrayList<>();
        List<String> fareClasses = stringListDetail("fareClasses");
        Object rawPrices = selectedItem.details.get("farePrices");
        if (rawPrices instanceof Map) {
            Map<?, ?> prices = (Map<?, ?>) rawPrices;
            for (String fareClass : fareClasses) {
                Object price = prices.get(fareClass);
                if (price instanceof Number && ((Number) price).longValue() > 0L) {
                    fares.add(new FlightFareOption(fareClass, ((Number) price).longValue()));
                }
            }
        }
        ArrayAdapter<FlightFareOption> fareAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, fares);
        fareAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        if (flightFareSpinner != null) {
            flightFareSpinner.setAdapter(fareAdapter);
            if (!fares.isEmpty()) {
                flightFareSpinner.setSelection(0);
                selectedFareClass = fares.get(0).code;
                selectedFarePriceVnd = fares.get(0).priceVnd;
                unitPriceView.setText(formatVnd(selectedFarePriceVnd));
            }
        }

        renderSeatGrid(4, "flight");
        updatePaymentState();
    }

    private void renderSeatGrid(int maximumSeats, String kind) {
        selectedSeats.clear();
        if (movieSeatGrid == null) return;
        movieSeatGrid.removeAllViews();
        List<String> availableSeats = stringListDetail("availableSeats");
        List<String> blockedSeats = stringListDetail("blockedSeats");
        List<String> seatLayout = stringListDetail("seatLayout");
        if (seatLayout.isEmpty()) seatLayout.addAll(availableSeats);
        int columns = "flight".equals(kind) ? 6 : 5;
        movieSeatGrid.setColumnCount(columns);
        for (int index = 0; index < seatLayout.size(); index++) {
            String seat = seatLayout.get(index);
            boolean blocked = blockedSeats.contains(seat) || !availableSeats.contains(seat);
            Button seatButton = new Button(this);
            seatButton.setText(seat);
            seatButton.setTextSize(10f);
            seatButton.setAllCaps(false);
            seatButton.setMinWidth(0);
            seatButton.setMinimumWidth(0);
            seatButton.setPadding(0, 0, 0, 0);
            seatButton.setEnabled(!blocked);
            seatButton.setBackgroundTintList(ColorStateList.valueOf(
                    blocked ? Color.parseColor("#E5E7EB") : Color.parseColor("#F3F4F6")));
            seatButton.setTextColor(blocked ? Color.parseColor("#9CA3AF") : Color.parseColor("#344054"));
            seatButton.setOnClickListener(v -> {
                if (selectedSeats.contains(seat)) {
                    selectedSeats.remove(seat);
                    seatButton.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#F3F4F6")));
                    seatButton.setTextColor(Color.parseColor("#344054"));
                } else if (selectedSeats.size() < maximumSeats && availableSeats.contains(seat)) {
                    selectedSeats.add(seat);
                    selectedSeats.sort(String::compareTo);
                    seatButton.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#D82D8B")));
                    seatButton.setTextColor(Color.WHITE);
                } else {
                    Toast.makeText(this, "Bạn chỉ có thể chọn tối đa " + maximumSeats + " ghế.",
                            Toast.LENGTH_SHORT).show();
                }
                updatePaymentState();
            });
            int row = index / columns;
            int column = index % columns;
            GridLayout.LayoutParams params = new GridLayout.LayoutParams(
                    GridLayout.spec(row), GridLayout.spec(column, 1f));
            params.width = 0;
            params.height = dp(44);
            params.setMargins(dp(3), dp(3), dp(3), dp(3));
            movieSeatGrid.addView(seatButton, params);
        }
    }

    private boolean isFlightFormReady() {
        if (selectedItem == null) return false;
        try {
            String date = fieldValue("travelDate");
            requireFutureDate(date, "Ngày khởi hành");
            if (!stringListDetail("availableDates").contains(date)) return false;
            if (selectedFlightDeparture == null || selectedFlightArrival == null
                    || !selectedFlightArrival.equals(flightArrivalFor(selectedFlightDeparture))) return false;
            Object rawPrices = selectedItem.details.get("farePrices");
            if (!(rawPrices instanceof Map) || selectedFareClass == null
                    || !stringListDetail("fareClasses").contains(selectedFareClass)) return false;
            Object price = ((Map<?, ?>) rawPrices).get(selectedFareClass);
            if (!(price instanceof Number)
                    || ((Number) price).longValue() != selectedFarePriceVnd) return false;
            List<String> available = stringListDetail("availableSeats");
            return selectedSeats.size() >= 1 && selectedSeats.size() <= 4
                    && available.containsAll(selectedSeats)
                    && new java.util.HashSet<>(selectedSeats).size() == selectedSeats.size();
        } catch (IllegalArgumentException error) {
            return false;
        }
    }

    private void addMovieShowtimeAndSeatControls() {
        TextView showtimeLabel = new TextView(this);
        showtimeLabel.setText("Suất chiếu");
        showtimeLabel.setTextSize(13f);
        showtimeLabel.setTypeface(null, android.graphics.Typeface.BOLD);
        showtimeLabel.setTextColor(getColor(R.color.tdt_text_primary));
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        labelParams.topMargin = dp(10);
        fieldsContainer.addView(showtimeLabel, labelParams);

        showtimeSpinner = new Spinner(this);
        showtimeSpinner.setBackgroundResource(R.drawable.bg_search_bar);
        showtimeSpinner.setPadding(dp(8), 0, dp(8), 0);
        fieldsContainer.addView(showtimeSpinner, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(52)));
        showtimeSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view,
                                       int position, long id) {
                Object value = parent.getItemAtPosition(position);
                selectedShowtime = value == null ? null : value.toString();
                updatePaymentState();
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {
                selectedShowtime = null;
                updatePaymentState();
            }
        });

        TextView seatLabel = new TextView(this);
        seatLabel.setText("Chọn ghế (tối đa 6)");
        seatLabel.setTextSize(13f);
        seatLabel.setTypeface(null, android.graphics.Typeface.BOLD);
        seatLabel.setTextColor(getColor(R.color.tdt_text_primary));
        LinearLayout.LayoutParams seatLabelParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        seatLabelParams.topMargin = dp(12);
        fieldsContainer.addView(seatLabel, seatLabelParams);

        TextView screenLabel = new TextView(this);
        screenLabel.setText("MÀN HÌNH");
        screenLabel.setGravity(android.view.Gravity.CENTER);
        screenLabel.setTextSize(11f);
        screenLabel.setTypeface(null, android.graphics.Typeface.BOLD);
        screenLabel.setTextColor(getColor(R.color.tdt_text_secondary));
        fieldsContainer.addView(screenLabel, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(34)));

        movieSeatGrid = new GridLayout(this);
        movieSeatGrid.setColumnCount(5);
        movieSeatGrid.setUseDefaultMargins(false);
        fieldsContainer.addView(movieSeatGrid, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView seatHelp = new TextView(this);
        seatHelp.setText("Màu hồng: ghế đã chọn • Màu xám: ghế không khả dụng");
        seatHelp.setTextSize(11f);
        seatHelp.setTextColor(getColor(R.color.tdt_text_secondary));
        seatHelp.setPadding(0, dp(6), 0, dp(4));
        fieldsContainer.addView(seatHelp);
        bindMovieShowtimesAndSeats();
    }

    private void bindMovieShowtimesAndSeats() {
        selectedSeats.clear();
        selectedShowtime = null;
        if (showtimeSpinner == null || movieSeatGrid == null) {
            updatePaymentState();
            return;
        }
        movieSeatGrid.removeAllViews();
        List<String> showtimes = stringListDetail("showtimes");
        ArrayAdapter<String> timeAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, showtimes);
        timeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        showtimeSpinner.setAdapter(timeAdapter);
        if (!showtimes.isEmpty()) {
            showtimeSpinner.setSelection(0);
            selectedShowtime = showtimes.get(0);
        }

        List<String> availableSeats = stringListDetail("availableSeats");
        List<String> blockedSeats = stringListDetail("blockedSeats");
        List<String> seatLayout = stringListDetail("seatLayout");
        if (seatLayout.isEmpty()) seatLayout.addAll(availableSeats);
        movieSeatGrid.setColumnCount(5);
        for (int index = 0; index < seatLayout.size(); index++) {
            String seat = seatLayout.get(index);
            boolean blocked = blockedSeats.contains(seat) || !availableSeats.contains(seat);
            Button seatButton = new Button(this);
            seatButton.setText(seat);
            seatButton.setTextSize(10f);
            seatButton.setAllCaps(false);
            seatButton.setMinWidth(0);
            seatButton.setMinimumWidth(0);
            seatButton.setPadding(0, 0, 0, 0);
            seatButton.setEnabled(!blocked);
            seatButton.setBackgroundTintList(ColorStateList.valueOf(
                    blocked ? Color.parseColor("#E5E7EB") : Color.parseColor("#F3F4F6")));
            seatButton.setTextColor(blocked ? Color.parseColor("#9CA3AF") : Color.parseColor("#344054"));
            seatButton.setOnClickListener(v -> {
                if (selectedSeats.contains(seat)) {
                    selectedSeats.remove(seat);
                    seatButton.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#F3F4F6")));
                    seatButton.setTextColor(Color.parseColor("#344054"));
                } else if (selectedSeats.size() < 6 && availableSeats.contains(seat)) {
                    selectedSeats.add(seat);
                    selectedSeats.sort(String::compareTo);
                    seatButton.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#D82D8B")));
                    seatButton.setTextColor(Color.WHITE);
                } else {
                    Toast.makeText(this, "Bạn chỉ có thể chọn tối đa 6 ghế.", Toast.LENGTH_SHORT).show();
                }
                updatePaymentState();
            });

            int row = index / 5;
            int column = index % 5;
            GridLayout.LayoutParams params = new GridLayout.LayoutParams(
                    GridLayout.spec(row), GridLayout.spec(column, 1f));
            params.width = 0;
            params.height = dp(44);
            params.setMargins(dp(3), dp(3), dp(3), dp(3));
            movieSeatGrid.addView(seatButton, params);
        }
        updatePaymentState();
    }

    private List<String> stringListDetail(String key) {
        List<String> values = new ArrayList<>();
        if (selectedItem == null || selectedItem.details == null) return values;
        Object raw = selectedItem.details.get(key);
        if (raw instanceof List) {
            for (Object value : (List<?>) raw) {
                if (value instanceof String) values.add((String) value);
            }
        }
        return values;
    }

    private boolean isHotelFormReady() {
        if (selectedItem == null) return false;
        try {
            String checkIn = fieldValue("checkInDate");
            String checkOut = fieldValue("checkOutDate");
            requireFutureDate(checkIn, "Ngày nhận phòng");
            requireFutureDate(checkOut, "Ngày trả phòng");
            if (checkOut.compareTo(checkIn) <= 0) return false;
            long nights = daysBetween(checkIn, checkOut);
            int maxGuests = selectedItem.details.get("maxGuests") instanceof Number
                    ? ((Number) selectedItem.details.get("maxGuests")).intValue() : 6;
            int guests = parseBoundedInt(fieldValue("guestCount"), 1, Math.min(6, maxGuests), "Số khách");
            return nights >= 1 && nights <= 7 && nights == currentQuantity() && guests > 0;
        } catch (IllegalArgumentException error) {
            return false;
        }
    }

    private boolean isFutureDateField(String key) {
        try {
            requireFutureDate(fieldValue(key), "Ngày xem");
            return true;
        } catch (IllegalArgumentException error) {
            return false;
        }
    }

    private void requireIsoDate(String value, String label) {
        try {
            SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            format.setLenient(false);
            Date parsed = format.parse(value);
            if (parsed == null || !format.format(parsed).equals(value)) throw new Exception();
        } catch (Exception error) {
            throw new IllegalArgumentException(label + " phải có dạng YYYY-MM-DD.");
        }
    }

    private void requireFutureDate(String value, String label) {
        requireIsoDate(value, label);
        try {
            SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            format.setLenient(false);
            Date parsed = format.parse(value);
            String today = format.format(new Date());
            if (parsed == null || value.compareTo(today) <= 0) {
                throw new IllegalArgumentException(label + " phải sau ngày hôm nay.");
            }
        } catch (java.text.ParseException error) {
            throw new IllegalArgumentException(label + " không hợp lệ.");
        }
    }

    private long daysBetween(String start, String end) {
        requireIsoDate(start, "Ngày nhận phòng");
        requireIsoDate(end, "Ngày trả phòng");
        try {
            SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            format.setLenient(false);
            Date from = format.parse(start);
            Date to = format.parse(end);
            return TimeUnit.MILLISECONDS.toDays(to.getTime() - from.getTime());
        } catch (Exception error) {
            return -1;
        }
    }

    private int parseBoundedInt(String value, int min, int max, String label) {
        try {
            int parsed = Integer.parseInt(value);
            if (parsed < min || parsed > max) throw new NumberFormatException();
            return parsed;
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException(label + " phải từ " + min + " đến " + max + ".");
        }
    }

    private String normalizeCategory(String value) {
        if (value == null) return null;
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        return normalized.matches("TOPUP|FLIGHT|HOTEL|MOVIE|SHOP|GIFT|INSURANCE") ? normalized : null;
    }

    private String categoryTitle(String value) {
        switch (value) {
            case "TOPUP": return "Nạp tiền điện thoại";
            case "FLIGHT": return "Đặt vé máy bay";
            case "HOTEL": return "Đặt phòng khách sạn";
            case "MOVIE": return "Đặt vé xem phim";
            case "SHOP": return "Mua sắm trực tuyến";
            case "GIFT": return "Quà tặng điện tử";
            case "INSURANCE": return "Bảo hiểm";
            default: return "Tiện ích";
        }
    }

    private void setStatus(String value) {
        if (statusView != null) statusView.setText(value == null ? "" : value);
    }

    private String formatVnd(long amount) {
        return NumberFormat.getNumberInstance(new Locale("vi", "VN")).format(amount) + " đ";
    }

    private String lastFour(String raw) {
        if (raw == null) return "••••";
        String value = raw.replaceAll("\\s+", "");
        return value.length() <= 4 ? value : value.substring(value.length() - 4);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
