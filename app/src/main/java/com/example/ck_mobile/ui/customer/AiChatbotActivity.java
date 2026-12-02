package com.example.ck_mobile.ui.customer;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.cardview.widget.CardView;

import com.example.ck_mobile.R;
import com.example.ck_mobile.model.ChatAction;
import com.example.ck_mobile.model.ChatMessage;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.google.android.material.chip.Chip;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class AiChatbotActivity extends BaseSecureActivity {

    private ImageButton btnBack;
    private ImageButton btnAddAttachment;
    private ImageButton btnVoiceInput;
    private View btnSend;
    private EditText etMessageInput;
    private ScrollView scrollView;
    private LinearLayout messagesContainer;

    private View typingIndicatorView;
    private String currentUid;
    private FirebaseFirestore db;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_CUSTOMER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_ai_chatbot);

        db = FirebaseFirestore.getInstance();

        btnBack = findViewById(R.id.btn_back);
        btnAddAttachment = findViewById(R.id.btn_add_attachment);
        btnVoiceInput = findViewById(R.id.btn_voice_input);
        btnSend = findViewById(R.id.btn_send);
        etMessageInput = findViewById(R.id.et_message_input);
        scrollView = findViewById(R.id.scroll_view);

        // Find the inner messages container layout inside ScrollView
        messagesContainer = findMessagesContainer();

        if (btnBack != null) {
            btnBack.setOnClickListener(v -> finish());
        }

        if (btnSend != null) {
            btnSend.setOnClickListener(v -> sendUserMessage());
        }

        if (btnAddAttachment != null) {
            btnAddAttachment.setOnClickListener(v ->
                    Toast.makeText(this, "Đính kèm tệp tin tài chính (PDF/Ảnh hóa đơn)", Toast.LENGTH_SHORT).show());
        }

        if (btnVoiceInput != null) {
            btnVoiceInput.setOnClickListener(v ->
                    Toast.makeText(this, "Đang lắng nghe giọng nói...", Toast.LENGTH_SHORT).show());
        }

        setupSuggestionChips();

        FirebaseUser currentUser = auth.getCurrentUser();
        if (currentUser != null) {
            currentUid = currentUser.getUid();
            loadChatHistoryFromFirestore();
        } else {
            showInitialGreetingMessage();
        }
    }

    private LinearLayout findMessagesContainer() {
        if (scrollView != null && scrollView.getChildCount() > 0) {
            View scrollContent = scrollView.getChildAt(0);
            if (scrollContent instanceof LinearLayout) {
                LinearLayout outer = (LinearLayout) scrollContent;
                for (int i = 0; i < outer.getChildCount(); i++) {
                    View child = outer.getChildAt(i);
                    if (child instanceof LinearLayout && !(child.getBackground() != null)) {
                        return (LinearLayout) child;
                    }
                }
                return outer;
            }
        }
        return null;
    }

    private void setupSuggestionChips() {
        View chipSpending = findViewById(R.id.chip_spending);
        View chipSavings = findViewById(R.id.chip_savings);
        View chipLimit = findViewById(R.id.chip_limit);

        View.OnClickListener chipListener = v -> {
            if (v instanceof Chip) {
                String prompt = ((Chip) v).getText().toString();
                if (etMessageInput != null) {
                    etMessageInput.setText(prompt);
                    sendUserMessage();
                }
            } else if (v instanceof TextView) {
                String prompt = ((TextView) v).getText().toString();
                if (etMessageInput != null) {
                    etMessageInput.setText(prompt);
                    sendUserMessage();
                }
            }
        };

        if (chipSpending != null) chipSpending.setOnClickListener(chipListener);
        if (chipSavings != null) chipSavings.setOnClickListener(chipListener);
        if (chipLimit != null) chipLimit.setOnClickListener(chipListener);
    }

    private void loadChatHistoryFromFirestore() {
        if (TextUtils.isEmpty(currentUid)) {
            showInitialGreetingMessage();
            return;
        }

        db.collection("users")
                .document(currentUid)
                .collection("chatbot_messages")
                .orderBy("timestamp", Query.Direction.ASCENDING)
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (querySnapshot == null || querySnapshot.isEmpty()) {
                        showInitialGreetingMessage();
                    } else {
                        if (messagesContainer != null) {
                            messagesContainer.removeAllViews();
                        }
                        for (DocumentSnapshot doc : querySnapshot.getDocuments()) {
                            String text = doc.getString("text");
                            Boolean isUser = doc.getBoolean("isUser");
                            String timeStr = doc.getString("timeLabel");

                            if (text != null && isUser != null) {
                                if (isUser) {
                                    renderUserMessageBubble(text, timeStr != null ? timeStr : "Vừa xong");
                                } else {
                                    renderBotMessageBubble(text, timeStr != null ? timeStr : "Vừa xong", generateActionsForText(text));
                                }
                            }
                        }
                        scrollToBottom();
                    }
                })
                .addOnFailureListener(e -> {
                    if (!isFinishing() && !isDestroyed()) {
                        showInitialGreetingMessage();
                    }
                });
    }

    private void showInitialGreetingMessage() {
        String greeting = "Xin chào! Tôi là trợ lý ảo AI TDT Bank Sovereign. Tôi có thể giúp gì cho bạn hôm nay?";
        String timeStr = getCurrentTimeString();
        List<ChatAction> actions = new ArrayList<>();
        actions.add(new ChatAction("Thanh toán tiền điện EVN", R.drawable.ic_bolt, UtilityBillPaymentActivity.class, "ELECTRICITY"));
        actions.add(new ChatAction("Nạp tiền điện thoại", R.drawable.ic_phone_iphone, UtilityServiceActivity.class, "TOPUP"));
        actions.add(new ChatAction("Xem lịch sử giao dịch", R.drawable.ic_bar_chart, TransactionHistoryActivity.class, null));

        renderBotMessageBubble(greeting, timeStr, actions);
        scrollToBottom();
    }

    private void sendUserMessage() {
        if (etMessageInput == null) return;
        String rawText = etMessageInput.getText().toString().trim();
        if (TextUtils.isEmpty(rawText)) return;

        etMessageInput.setText("");
        String timeStr = getCurrentTimeString();

        // 1. Render User message
        renderUserMessageBubble(rawText, timeStr);
        saveMessageToFirestore(rawText, true, timeStr);
        scrollToBottom();

        // 2. Show Bot typing indicator
        showTypingIndicator();

        // 3. Process Bot intent response after 0.8s delay
        handler.postDelayed(() -> {
            hideTypingIndicator();
            processBotResponse(rawText);
        }, 800);
    }

    private void processBotResponse(String userPrompt) {
        String lower = userPrompt.toLowerCase(Locale.getDefault());
        String botReply;
        List<ChatAction> actions = new ArrayList<>();

        if (lower.contains("điện thoại") || lower.contains("nạp đt") || lower.contains("thẻ cào") || lower.contains("sđt")) {
            botReply = "Bạn muốn nạp tiền điện thoại đúng không? Nhấp vào nút bên dưới để chọn nhà mạng và mệnh giá nạp ngay nhé!";
            actions.add(new ChatAction("Nạp tiền điện thoại ngay", R.drawable.ic_phone_iphone, UtilityServiceActivity.class, "TOPUP"));
        } else if (lower.contains("điện") || lower.contains("nước") || lower.contains("hóa đơn") || lower.contains("evn") || lower.contains("sawaco")) {
            botReply = "Tôi có thể hỗ trợ bạn tra cứu và thanh toán hóa đơn Điện EVN hoặc Tiền nước SAWACO tức thì!";
            actions.add(new ChatAction("Thanh toán tiền điện", R.drawable.ic_bolt, UtilityBillPaymentActivity.class, "ELECTRICITY"));
            actions.add(new ChatAction("Thanh toán tiền nước", R.drawable.ic_water_drop, UtilityBillPaymentActivity.class, "WATER"));
        } else if (lower.contains("chuyển tiền") || lower.contains("chuyển khoản") || lower.contains("chuyển nội bộ") || lower.contains("napas")) {
            botReply = "Dịch vụ chuyển tiền TDT Bank hoạt động 24/7 với 0% phí giao dịch. Bạn muốn chọn hình thức chuyển tiền nào?";
            actions.add(new ChatAction("Chuyển tiền nội bộ TDT Bank", R.drawable.ic_sync_alt, InternalTransferActivity.class, null));
            actions.add(new ChatAction("Chuyển liên ngân hàng Napas 24/7", R.drawable.ic_account_balance, InterbankTransferActivity.class, null));
        } else if (lower.contains("nạp tiền") || lower.contains("rút tiền") || lower.contains("máy atm")) {
            botReply = "Bạn có thể thực hiện Nạp / Rút tiền trực tuyến hoặc đến các cây ATM TDT Bank gần nhất.";
            actions.add(new ChatAction("Nạp / Rút tiền", R.drawable.ic_swap_vert, CashTransactionActivity.class, "DEPOSIT"));
            actions.add(new ChatAction("Tìm chi nhánh / ATM gần đây", R.drawable.ic_location_on, CustomerBranchMapActivity.class, null));
        } else if (lower.contains("lịch sử") || lower.contains("giao dịch") || lower.contains("sao kê") || lower.contains("chi tiêu")) {
            botReply = "Dưới đây là phím tắt giúp bạn kiểm tra toàn bộ lịch sử biến động số dư và sao kê tài khoản:";
            actions.add(new ChatAction("Xem lịch sử giao dịch tháng này", R.drawable.ic_bar_chart, TransactionHistoryActivity.class, null));
        } else if (lower.contains("chi nhánh") || lower.contains("địa chỉ") || lower.contains("atm") || lower.contains("bản đồ")) {
            botReply = "TDT Bank có hơn 15 chi nhánh và cây ATM quanh khu vực TP.HCM. Bạn có thể định vị GPS chi nhánh gần nhất ngay bên dưới:";
            actions.add(new ChatAction("Xem bản đồ chi nhánh gần nhất", R.drawable.ic_location_on, CustomerBranchMapActivity.class, null));
        } else if (lower.contains("lãi suất") || lower.contains("tiết kiệm")) {
            botReply = "Lãi suất tài khoản Tiết kiệm TDT Bank Sovereign hiện tại lên tới 6.8%/năm! Bạn có thể xem chi tiết tài khoản tiết kiệm của mình:";
            actions.add(new ChatAction("Quản lý tài khoản tiết kiệm", R.drawable.ic_savings, CustomerAccountsActivity.class, null));
        } else if (lower.contains("đổi mật khẩu") || lower.contains("hồ sơ") || lower.contains("thông tin")) {
            botReply = "Để chỉnh sửa thông tin cá nhân hoặc đổi mật khẩu bảo mật, bạn vui lòng truy cập trang Quản lý Hồ sơ:";
            actions.add(new ChatAction("Cập nhật thông tin hồ sơ", R.drawable.ic_edit, EditProfileActivity.class, null));
            actions.add(new ChatAction("Đổi mật khẩu tài khoản", R.drawable.ic_lock, ChangePasswordActivity.class, null));
        } else {
            botReply = "Cảm ơn bạn đã hỏi! Tôi đã ghi nhận yêu cầu: \"" + userPrompt + "\". Tôi có thể hỗ trợ bạn thực hiện nhanh các tác vụ ngân hàng dưới đây:";
            actions.add(new ChatAction("Nạp tiền điện thoại", R.drawable.ic_phone_iphone, UtilityServiceActivity.class, "TOPUP"));
            actions.add(new ChatAction("Thanh toán tiền điện/nước", R.drawable.ic_bolt, UtilityBillPaymentActivity.class, "ELECTRICITY"));
            actions.add(new ChatAction("Xem lịch sử giao dịch", R.drawable.ic_bar_chart, TransactionHistoryActivity.class, null));
        }

        String timeStr = getCurrentTimeString();
        renderBotMessageBubble(botReply, timeStr, actions);
        saveMessageToFirestore(botReply, false, timeStr);
        scrollToBottom();
    }

    private List<ChatAction> generateActionsForText(String text) {
        List<ChatAction> actions = new ArrayList<>();
        if (text == null) return actions;
        String lower = text.toLowerCase(Locale.getDefault());
        if (lower.contains("điện thoại")) {
            actions.add(new ChatAction("Nạp tiền điện thoại ngay", R.drawable.ic_phone_iphone, UtilityServiceActivity.class, "TOPUP"));
        } else if (lower.contains("điện") || lower.contains("nước")) {
            actions.add(new ChatAction("Thanh toán tiền điện/nước", R.drawable.ic_bolt, UtilityBillPaymentActivity.class, "ELECTRICITY"));
        } else if (lower.contains("lịch sử") || lower.contains("giao dịch")) {
            actions.add(new ChatAction("Xem lịch sử giao dịch", R.drawable.ic_bar_chart, TransactionHistoryActivity.class, null));
        } else if (lower.contains("chi nhánh") || lower.contains("atm")) {
            actions.add(new ChatAction("Xem bản đồ chi nhánh", R.drawable.ic_location_on, CustomerBranchMapActivity.class, null));
        }
        return actions;
    }

    private void renderUserMessageBubble(String text, String timeStr) {
        if (messagesContainer == null) return;

        LinearLayout userRow = new LinearLayout(this);
        userRow.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        userRow.setOrientation(LinearLayout.VERTICAL);
        userRow.setGravity(android.view.Gravity.END);
        userRow.setPadding(0, 16, 0, 0);

        CardView card = new CardView(this);
        card.setCardBackgroundColor(getResources().getColor(R.color.tdt_brand_primary));
        card.setRadius(dpToPx(16));
        card.setCardElevation(dpToPx(1));

        TextView tvText = new TextView(this);
        tvText.setText(text);
        tvText.setTextColor(getResources().getColor(R.color.tdt_on_primary));
        tvText.setTextSize(14);
        tvText.setPadding(dpToPx(14), dpToPx(12), dpToPx(14), dpToPx(12));
        tvText.setMaxWidth(dpToPx(280));

        card.addView(tvText);
        userRow.addView(card);

        TextView tvTime = new TextView(this);
        tvTime.setText(timeStr);
        tvTime.setTextColor(getResources().getColor(R.color.tdt_text_secondary));
        tvTime.setTextSize(11);
        tvTime.setPadding(0, dpToPx(4), dpToPx(4), 0);

        userRow.addView(tvTime);
        messagesContainer.addView(userRow);
    }

    private void renderBotMessageBubble(String text, String timeStr, List<ChatAction> actions) {
        if (messagesContainer == null) return;

        LinearLayout botRow = new LinearLayout(this);
        botRow.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        botRow.setOrientation(LinearLayout.VERTICAL);
        botRow.setGravity(android.view.Gravity.START);
        botRow.setPadding(0, 16, 0, 0);

        CardView card = new CardView(this);
        card.setCardBackgroundColor(getResources().getColor(R.color.tdt_surface_container_lowest));
        card.setRadius(dpToPx(16));
        card.setCardElevation(dpToPx(1));

        LinearLayout cardContent = new LinearLayout(this);
        cardContent.setOrientation(LinearLayout.VERTICAL);
        cardContent.setPadding(dpToPx(14), dpToPx(12), dpToPx(14), dpToPx(12));

        TextView tvText = new TextView(this);
        tvText.setText(text);
        tvText.setTextColor(getResources().getColor(R.color.tdt_text_primary));
        tvText.setTextSize(14);
        cardContent.addView(tvText);

        if (actions != null && !actions.isEmpty()) {
            LinearLayout actionsContainer = new LinearLayout(this);
            actionsContainer.setOrientation(LinearLayout.VERTICAL);
            actionsContainer.setPadding(0, dpToPx(10), 0, 0);

            for (ChatAction action : actions) {
                LinearLayout btnAction = new LinearLayout(this);
                btnAction.setOrientation(LinearLayout.HORIZONTAL);
                btnAction.setGravity(android.view.Gravity.CENTER_VERTICAL);
                btnAction.setBackgroundResource(R.drawable.bg_quick_action);
                btnAction.setPadding(dpToPx(12), dpToPx(10), dpToPx(12), dpToPx(10));

                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                params.setMargins(0, 0, 0, dpToPx(8));
                btnAction.setLayoutParams(params);

                TextView tvActionTitle = new TextView(this);
                tvActionTitle.setText(action.getTitle());
                tvActionTitle.setTextColor(getResources().getColor(R.color.tdt_brand_primary));
                tvActionTitle.setTextSize(13);
                tvActionTitle.setTypeface(null, android.graphics.Typeface.BOLD);
                tvActionTitle.setLayoutParams(new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));

                btnAction.addView(tvActionTitle);

                btnAction.setOnClickListener(v -> {
                    Intent intent = new Intent(this, action.getTargetActivityClass());
                    if (action.getExtraType() != null) {
                        intent.putExtra("EXTRA_TYPE", action.getExtraType());
                    }
                    startActivity(intent);
                });

                actionsContainer.addView(btnAction);
            }
            cardContent.addView(actionsContainer);
        }

        card.addView(cardContent);
        botRow.addView(card);

        TextView tvTime = new TextView(this);
        tvTime.setText(timeStr);
        tvTime.setTextColor(getResources().getColor(R.color.tdt_text_secondary));
        tvTime.setTextSize(11);
        tvTime.setPadding(dpToPx(4), dpToPx(4), 0, 0);

        botRow.addView(tvTime);
        messagesContainer.addView(botRow);
    }

    private void showTypingIndicator() {
        if (messagesContainer == null) return;
        hideTypingIndicator();

        typingIndicatorView = LayoutInflater.from(this).inflate(
                R.layout.activity_ai_chatbot, messagesContainer, false);
        // Add indicator row
        TextView tvTyping = new TextView(this);
        tvTyping.setTag("TYPING_INDICATOR");
        tvTyping.setText("🤖 TDT Sovereign Bot đang suy nghĩ...");
        tvTyping.setTextColor(getResources().getColor(R.color.tdt_text_secondary));
        tvTyping.setTextSize(12);
        tvTyping.setPadding(dpToPx(8), dpToPx(12), 0, dpToPx(8));

        messagesContainer.addView(tvTyping);
        scrollToBottom();
    }

    private void hideTypingIndicator() {
        if (messagesContainer == null) return;
        View indicator = messagesContainer.findViewWithTag("TYPING_INDICATOR");
        if (indicator != null) {
            messagesContainer.removeView(indicator);
        }
    }

    private void saveMessageToFirestore(String text, boolean isUser, String timeLabel) {
        if (TextUtils.isEmpty(currentUid)) return;

        try {
            Map<String, Object> msg = new HashMap<>();
            msg.put("text", text);
            msg.put("isUser", isUser);
            msg.put("timeLabel", timeLabel);
            msg.put("timestamp", System.currentTimeMillis());

            db.collection("users")
                    .document(currentUid)
                    .collection("chatbot_messages")
                    .add(msg);
        } catch (Exception ignored) {
            // Local smooth fallback
        }
    }

    private void scrollToBottom() {
        if (scrollView != null) {
            scrollView.post(() -> scrollView.fullScroll(ScrollView.FOCUS_DOWN));
        }
    }

    private String getCurrentTimeString() {
        return new SimpleDateFormat("HH:mm, dd/MM", Locale.getDefault()).format(new Date());
    }

    private int dpToPx(int dp) {
        float density = getResources().getDisplayMetrics().density;
        return Math.round(dp * density);
    }
}
