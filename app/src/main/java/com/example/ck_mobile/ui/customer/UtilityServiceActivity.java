package com.example.ck_mobile.ui.customer;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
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
import com.google.android.material.button.MaterialButton;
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
    private TextView providerLabelView;
    private TextView productLabelView;
    private LinearLayout fieldsContainer;
    private TextView titleView;
    private TextView descriptionView;
    private TextView unitPriceView;
    private TextView totalView;
    private TextView accountView;
    private TextView balanceView;
    private TextView statusView;
    private MaterialButton payButton;
    private final Map<String, EditText> fields = new HashMap<>();
    private final List<UtilityCheckoutRepository.UtilityItem> visibleCatalogItems = new ArrayList<>();
    private final List<TopUpProviderOption> topUpProviders = new ArrayList<>();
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
        totalView = findViewById(R.id.tv_utility_total);
        accountView = findViewById(R.id.tv_utility_source_account);
        balanceView = findViewById(R.id.tv_utility_available_balance);
        statusView = findViewById(R.id.tv_utility_status);
        payButton = findViewById(R.id.btn_utility_pay);

        titleView.setText(categoryTitle(category));
        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
        payButton.setEnabled(false);
        payButton.setOnClickListener(v -> confirmPurchase());
        configureCategoryPresentation();
        View serviceNotice = findViewById(R.id.tv_utility_demo_notice);
        if ("TOPUP".equals(category) && serviceNotice != null) {
            serviceNotice.setVisibility(View.GONE);
        }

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
                } else {
                    bindProductOptions(catalogItems);
                }
                setStatus("TOPUP".equals(category)
                        ? "Đã tải " + catalogItems.size() + " mệnh giá từ Firestore."
                        : "Đã tải " + catalogItems.size() + " lựa chọn từ Firestore. Đây là dịch vụ mô phỏng.");
                updatePaymentState();
            }

            @Override
            public void onError(String message) {
                loadingCatalog = false;
                if ("TOPUP".equals(category)) {
                    topUpProviders.clear();
                    selectedItem = null;
                    bindProductOptions(new ArrayList<>());
                    descriptionView.setText("Chưa có danh mục nhà mạng hoặc mệnh giá nạp. Vui lòng kiểm tra dữ liệu utility_catalog.");
                    setStatus("Không tải được danh mục nạp tiền: " + message);
                } else {
                    setStatus(message);
                }
                updatePaymentState();
                Toast.makeText(UtilityServiceActivity.this,
                        "TOPUP".equals(category)
                                ? "Danh mục nạp tiền chưa sẵn sàng. Kiểm tra utility_catalog trên Firestore."
                                : message,
                        Toast.LENGTH_LONG).show();
            }
        });
    }

    private void configureCategoryPresentation() {
        boolean isTopUp = "TOPUP".equals(category);
        providerLabelView.setVisibility(isTopUp ? View.VISIBLE : View.GONE);
        providerSpinner.setVisibility(isTopUp ? View.VISIBLE : View.GONE);
        productLabelView.setText(isTopUp ? "Mệnh giá nạp" : "Chọn dịch vụ / sản phẩm");
        if (isTopUp) {
            providerLabelView.setText("Nhà mạng");
            descriptionView.setText("Chọn nhà mạng, mệnh giá và nhập số điện thoại nhận tiền.");
            payButton.setText("Nạp tiền");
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
                : "MOVIE".equals(category) ? 6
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
        quantitySpinner.setVisibility(maximum == 1 ? View.GONE : View.VISIBLE);
        TextView quantityLabel = findViewById(R.id.tv_utility_quantity_label);
        if (quantityLabel != null) quantityLabel.setVisibility(maximum == 1 ? View.GONE : View.VISIBLE);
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
                addReadOnlyField("Hành trình", "Lộ trình được lấy từ sản phẩm đã chọn.");
                addField("Ngày khởi hành", "YYYY-MM-DD", InputType.TYPE_CLASS_DATETIME
                        | InputType.TYPE_DATETIME_VARIATION_DATE, "travelDate");
                break;
            case "HOTEL":
                addField("Ngày nhận phòng", "YYYY-MM-DD", InputType.TYPE_CLASS_DATETIME
                        | InputType.TYPE_DATETIME_VARIATION_DATE, "checkInDate");
                addField("Ngày trả phòng", "YYYY-MM-DD", InputType.TYPE_CLASS_DATETIME
                        | InputType.TYPE_DATETIME_VARIATION_DATE, "checkOutDate");
                addField("Số khách", "Từ 1 đến 6", InputType.TYPE_CLASS_NUMBER, "guestCount");
                quantitySpinner.setVisibility(View.VISIBLE);
                break;
            case "MOVIE":
                addField("Ngày xem", "YYYY-MM-DD", InputType.TYPE_CLASS_DATETIME
                        | InputType.TYPE_DATETIME_VARIATION_DATE, "showDate");
                addField("Suất chiếu", "HH:mm (ví dụ 19:30)", InputType.TYPE_CLASS_DATETIME
                        | InputType.TYPE_DATETIME_VARIATION_TIME, "showTime");
                break;
            case "SHOP":
                addField("Địa chỉ giao hàng", "Số nhà, đường, phường/xã, tỉnh/thành phố",
                        InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES,
                        "deliveryAddress");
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

    private void bindSelectedItem() {
        if (selectedItem == null) {
            descriptionView.setText("Không có sản phẩm khả dụng.");
            unitPriceView.setText("—");
        } else {
            descriptionView.setText(selectedItem.providerName + " • " + selectedItem.description);
            unitPriceView.setText(formatVnd(selectedItem.priceVnd));
            if ("FLIGHT".equals(category)) {
                String from = detailString("originCity");
                String to = detailString("destinationCity");
                descriptionView.setText(selectedItem.providerName + " • " + from + " → " + to);
            } else if ("HOTEL".equals(category)) {
                descriptionView.setText(selectedItem.providerName + " • "
                        + detailString("hotelName") + " • " + detailString("city"));
            } else if ("MOVIE".equals(category)) {
                descriptionView.setText(selectedItem.providerName + " • "
                        + detailString("movieTitle") + " • " + detailString("cinemaName"));
            } else if ("TOPUP".equals(category)) {
                descriptionView.setText("Nhà mạng: " + selectedItem.providerName
                        + " • Nạp tiền trả trước");
            }
        }
        updateTotal();
        updatePaymentState();
    }

    private void updateTotal() {
        if (selectedItem == null) {
            totalView.setText("—");
        } else {
            int quantity = currentQuantity();
            long total = selectedItem.priceVnd * quantity;
            totalView.setText(formatVnd(total));
        }
        boolean topUpPhoneValid = !"TOPUP".equals(category)
                || fieldValue("phoneNumber").matches("^0[0-9]{9}$");
        boolean valid = !loadingCatalog && !paying && selectedItem != null
                && checkingAccount != null && currentAmount() > 0L
                && currentAmount() < 10000000L && topUpPhoneValid;
        payButton.setEnabled(valid);
    }

    private int currentQuantity() {
        if ("TOPUP".equals(category)) return 1;
        if (quantitySpinner == null || quantitySpinner.getSelectedItemPosition() < 0) return 1;
        return quantitySpinner.getSelectedItemPosition() + 1;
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
                details.put("originCity", detailString("originCity"));
                details.put("destinationCity", detailString("destinationCity"));
                details.put("travelDate", date);
                details.put("passengerCount", quantity);
                break;
            }
            case "HOTEL": {
                String checkIn = fieldValue("checkInDate");
                String checkOut = fieldValue("checkOutDate");
                requireFutureDate(checkIn, "Ngày nhận phòng");
                requireIsoDate(checkOut, "Ngày trả phòng");
                long nights = daysBetween(checkIn, checkOut);
                if (nights < 1 || nights > 7 || nights != quantity) {
                    throw new IllegalArgumentException("Số đêm phải từ 1 đến 7 và khớp số đêm đã chọn.");
                }
                int guests = parseBoundedInt(fieldValue("guestCount"), 1, 6, "Số khách");
                details.put("hotelName", detailString("hotelName"));
                details.put("city", detailString("city"));
                details.put("checkInDate", checkIn);
                details.put("checkOutDate", checkOut);
                details.put("nightCount", (int) nights);
                details.put("guestCount", guests);
                break;
            }
            case "MOVIE": {
                String date = fieldValue("showDate");
                String time = fieldValue("showTime");
                requireFutureDate(date, "Ngày xem");
                if (!time.matches("^([01][0-9]|2[0-3]):[0-5][0-9]$")) {
                    throw new IllegalArgumentException("Suất chiếu phải có dạng HH:mm, ví dụ 19:30.");
                }
                List<String> seats = new ArrayList<>();
                for (int i = 1; i <= quantity; i++) seats.add("A" + (i + 1));
                details.put("movieTitle", detailString("movieTitle"));
                details.put("cinemaName", detailString("cinemaName"));
                details.put("showDate", date);
                details.put("showTime", time);
                details.put("seats", seats);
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
        long amount = selectedItem.priceVnd * quantity;
        if (amount > (long) checkingAccount.getBalance()) {
            Toast.makeText(this, "Số dư khả dụng không đủ để thực hiện giao dịch.", Toast.LENGTH_LONG).show();
            return;
        }
        String summary;
        String dialogTitle;
        String actionLabel;
        if ("TOPUP".equals(category)) {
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
                    else pay(orderDetails, quantity);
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
    }

    private long currentAmount() {
        return selectedItem == null ? 0L : selectedItem.priceVnd * currentQuantity();
    }

    private String fieldValue(String key) {
        EditText edit = fields.get(key);
        return edit == null || edit.getText() == null ? "" : edit.getText().toString().trim();
    }

    private String detailString(String key) {
        if (selectedItem == null) return "";
        Object value = selectedItem.details.get(key);
        return value instanceof String ? ((String) value).trim() : "";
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
