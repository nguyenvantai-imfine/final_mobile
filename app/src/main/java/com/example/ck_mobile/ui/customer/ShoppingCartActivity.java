package com.example.ck_mobile.ui.customer;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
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
import com.google.android.material.card.MaterialCardView;
import com.google.firebase.auth.FirebaseUser;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ShoppingCartActivity extends BaseSecureActivity {
    private String uid;
    private AccountRepository accountRepository;
    private UtilityCheckoutRepository utilityRepository;
    private BankAccount checkingAccount;
    private final Map<String, UtilityCheckoutRepository.UtilityItem> catalogById = new HashMap<>();

    private LinearLayout cartItemsContainer;
    private EditText addressInput;
    private TextView emptyView;
    private TextView totalView;
    private TextView accountView;
    private TextView balanceView;
    private TextView statusView;
    private Button checkoutButton;
    private boolean loadingCatalog = true;
    private boolean catalogLoadedSuccessfully;
    private boolean loadingAccount = true;

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_CUSTOMER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_shopping_cart);

        cartItemsContainer = findViewById(R.id.layout_shop_cart_items);
        addressInput = findViewById(R.id.input_shop_delivery_address);
        emptyView = findViewById(R.id.tv_shop_cart_empty);
        totalView = findViewById(R.id.tv_shop_cart_total);
        accountView = findViewById(R.id.tv_shop_cart_account);
        balanceView = findViewById(R.id.tv_shop_cart_balance);
        statusView = findViewById(R.id.tv_shop_cart_status);
        checkoutButton = findViewById(R.id.btn_shop_cart_checkout);

        findViewById(R.id.btn_shop_cart_back).setOnClickListener(v -> finish());
        checkoutButton.setEnabled(false);
        checkoutButton.setOnClickListener(v -> confirmCheckout());

        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            finish();
            return;
        }
        uid = user.getUid();
        accountRepository = new AccountRepository();
        utilityRepository = new UtilityCheckoutRepository();
        loadAccount();
        loadCatalog();
    }

    private void loadAccount() {
        loadingAccount = true;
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
                loadingAccount = false;
                if (checkingAccount == null) {
                    accountView.setText("Không tìm thấy tài khoản Checking ACTIVE.");
                    balanceView.setText("Không thể thanh toán");
                } else {
                    accountView.setText("Checking •••• " + lastFour(checkingAccount.getAccountNumber()));
                    balanceView.setText("Số dư khả dụng: " + formatVnd((long) checkingAccount.getBalance()));
                }
                renderCart();
            }

            @Override
            public void onError(String message) {
                loadingAccount = false;
                setStatus("Không tải được tài khoản: " + message);
                renderCart();
            }
        });
    }

    private void loadCatalog() {
        loadingCatalog = true;
        utilityRepository.loadCatalog("SHOP", new UtilityCheckoutRepository.CatalogCallback() {
            @Override
            public void onSuccess(List<UtilityCheckoutRepository.UtilityItem> items) {
                if (isFinishing() || isDestroyed()) return;
                catalogById.clear();
                for (UtilityCheckoutRepository.UtilityItem item : items) {
                    catalogById.put(item.id, item);
                }
                catalogLoadedSuccessfully = true;
                loadingCatalog = false;
                renderCart();
            }

            @Override
            public void onError(String message) {
                catalogLoadedSuccessfully = false;
                loadingCatalog = false;
                setStatus("Không tải được danh mục sản phẩm. Giỏ hàng chưa bị xóa: " + message);
                renderCart();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (uid != null && cartItemsContainer != null && !loadingCatalog) renderCart();
    }

    private void renderCart() {
        if (cartItemsContainer == null) return;
        cartItemsContainer.removeAllViews();
        Map<String, Integer> cart = ShopCartStore.getItems(this, uid);
        long total = 0L;
        int visibleLines = 0;

        for (Map.Entry<String, Integer> entry : cart.entrySet()) {
            UtilityCheckoutRepository.UtilityItem item = catalogById.get(entry.getKey());
            if (item == null) {
                if (catalogLoadedSuccessfully) {
                    ShopCartStore.remove(this, uid, entry.getKey());
                }
                continue;
            }
            int quantity = entry.getValue();
            total += item.priceVnd * quantity;
            visibleLines++;
            cartItemsContainer.addView(createCartRow(item, quantity));
        }

        emptyView.setVisibility(cart.isEmpty() ? View.VISIBLE : View.GONE);
        if (!catalogLoadedSuccessfully && !cart.isEmpty()) {
            emptyView.setText("Không thể tải danh mục sản phẩm. Giỏ hàng của bạn vẫn được giữ lại.");
        } else {
            emptyView.setText("Giỏ hàng đang trống");
        }
        totalView.setText(formatVnd(total));
        updateCheckoutState(total, visibleLines);
        if (!loadingCatalog && !catalogLoadedSuccessfully) {
            setStatus("Danh mục chưa tải được. Hãy kiểm tra kết nối rồi thử lại.");
        } else if (!loadingCatalog && cart.isEmpty()) {
            setStatus("Giỏ hàng đang trống. Hãy quay lại cửa hàng để thêm sản phẩm.");
        } else if (!loadingCatalog && !loadingAccount) {
            setStatus("Có " + visibleLines + " mặt hàng khác nhau trong giỏ hàng.");
        }
    }

    private View createCartRow(UtilityCheckoutRepository.UtilityItem item, int quantity) {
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

        TextView title = textView(item.title, 15, true, R.color.tdt_text_primary);
        content.addView(title);
        TextView provider = textView(item.providerName + " • " + formatVnd(item.priceVnd) + " / sản phẩm",
                12, false, R.color.tdt_text_secondary);
        LinearLayout.LayoutParams providerParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        providerParams.topMargin = dp(4);
        content.addView(provider, providerParams);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        actionParams.topMargin = dp(10);
        content.addView(actions, actionParams);

        Button minus = actionButton("−");
        Button plus = actionButton("+");
        Button remove = actionButton("Xóa");
        TextView quantityText = textView("Số lượng: " + quantity, 13, true, R.color.tdt_text_primary);
        LinearLayout.LayoutParams quantityParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        actions.addView(quantityText, quantityParams);
        actions.addView(minus);
        actions.addView(plus);
        actions.addView(remove);

        minus.setEnabled(quantity > 1);
        minus.setOnClickListener(v -> {
            ShopCartStore.setQuantity(this, uid, item.id, quantity - 1);
            renderCart();
        });
        plus.setEnabled(quantity < 5);
        plus.setOnClickListener(v -> {
            ShopCartStore.setQuantity(this, uid, item.id, quantity + 1);
            renderCart();
        });
        remove.setOnClickListener(v -> {
            ShopCartStore.remove(this, uid, item.id);
            renderCart();
        });
        return card;
    }

    private void confirmCheckout() {
        Map<String, Integer> cart = ShopCartStore.getItems(this, uid);
        if (cart.isEmpty()) {
            Toast.makeText(this, "Giỏ hàng đang trống.", Toast.LENGTH_SHORT).show();
            return;
        }
        String address = addressInput.getText() == null
                ? "" : addressInput.getText().toString().trim();
        if (address.length() < 10 || address.length() > 200) {
            addressInput.setError("Địa chỉ phải từ 10 đến 200 ký tự.");
            addressInput.requestFocus();
            return;
        }
        if (checkingAccount == null) return;

        List<UtilityCheckoutRepository.UtilityItem> items = new ArrayList<>();
        long total = 0L;
        StringBuilder summary = new StringBuilder("Các sản phẩm trong giỏ hàng:\n");
        for (Map.Entry<String, Integer> entry : cart.entrySet()) {
            UtilityCheckoutRepository.UtilityItem item = catalogById.get(entry.getKey());
            if (item == null) {
                Toast.makeText(this, "Một sản phẩm không còn khả dụng. Hãy tải lại giỏ hàng.",
                        Toast.LENGTH_LONG).show();
                loadCatalog();
                return;
            }
            items.add(item);
            long lineTotal = item.priceVnd * entry.getValue();
            total += lineTotal;
            summary.append("\n• ").append(item.title)
                    .append(" × ").append(entry.getValue())
                    .append(" = ").append(formatVnd(lineTotal));
        }
        if (total <= 0L || total >= 10000000L) {
            Toast.makeText(this, "Tổng giỏ hàng phải nhỏ hơn 10.000.000 đ.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        if (total > (long) checkingAccount.getBalance()) {
            Toast.makeText(this, "Số dư Checking không đủ thanh toán.", Toast.LENGTH_LONG).show();
            return;
        }
        final long checkoutTotal = total;
        summary.append("\n\nĐịa chỉ giao hàng: ").append(address)
                .append("\nTổng thanh toán: ").append(formatVnd(checkoutTotal))
                .append("\nNguồn tiền: Checking •••• ").append(lastFour(checkingAccount.getAccountNumber()))
                .append("\n\nXác thực OTP trước khi trừ tiền và ghi nhận đơn hàng.");
        new AlertDialog.Builder(this)
                .setTitle("Xác nhận giỏ hàng")
                .setMessage(summary.toString())
                .setNegativeButton("Tiếp tục mua sắm", null)
                .setPositiveButton("Xác thực OTP", (dialog, which) -> launchCartOtp(items, cart, address, checkoutTotal))
                .show();
    }

    private void launchCartOtp(List<UtilityCheckoutRepository.UtilityItem> items,
                               Map<String, Integer> cart, String address, long total) {
        if (items.isEmpty() || checkingAccount == null) return;
        UtilityCheckoutRepository.UtilityItem first = items.get(0);
        ArrayList<HashMap<String, Object>> lines = new ArrayList<>();
        for (UtilityCheckoutRepository.UtilityItem item : items) {
            HashMap<String, Object> row = new HashMap<>();
            row.put("itemId", item.id);
            row.put("quantity", cart.get(item.id));
            lines.add(row);
        }
        HashMap<String, Object> details = new HashMap<>();
        details.put("deliveryAddress", address);
        details.put("cartItems", lines);

        Intent intent = new Intent(this, CashTransactionOtpActivity.class);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_ACCOUNT_ID, checkingAccount.getAccountId());
        intent.putExtra(CashTransactionOtpActivity.EXTRA_ACCOUNT_NUMBER, checkingAccount.getAccountNumber());
        intent.putExtra(CashTransactionOtpActivity.EXTRA_TYPE, "SHOP");
        intent.putExtra(CashTransactionOtpActivity.EXTRA_AMOUNT, total);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_UTILITY_ITEM_ID, first.id);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_UTILITY_PROVIDER_NAME, first.providerName);
        intent.putExtra(CashTransactionOtpActivity.EXTRA_UTILITY_DETAILS, details);
        startActivity(intent);
    }

    private void updateCheckoutState(long total, int lines) {
        boolean enabled = !loadingCatalog && catalogLoadedSuccessfully && !loadingAccount
                && checkingAccount != null && lines > 0
                && total > 0L && total < 10000000L;
        checkoutButton.setEnabled(enabled);
        if (loadingCatalog || loadingAccount) {
            checkoutButton.setText("Đang tải...");
        } else {
            checkoutButton.setText("Thanh toán • " + ShopCartStore.getItemCount(this, uid) + " món");
        }
    }

    private void setStatus(String value) {
        if (statusView != null) statusView.setText(value == null ? "" : value);
    }

    private TextView textView(String value, int size, boolean bold, int colorResource) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(getColor(colorResource));
        if (bold) view.setTypeface(null, android.graphics.Typeface.BOLD);
        return view;
    }

    private Button actionButton(String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(12f);
        button.setAllCaps(false);
        button.setMinWidth(dp(42));
        button.setMinimumWidth(dp(42));
        button.setPadding(dp(4), 0, dp(4), 0);
        return button;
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
