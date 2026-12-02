package com.example.ck_mobile.ui.customer;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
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
    private TextView tvTitle;
    private EditText etMessageInput;
    private ScrollView scrollView;
    private LinearLayout messagesContainer;

    private View staticTypingIndicator;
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
        tvTitle = findViewById(R.id.tv_title);
        btnAddAttachment = findViewById(R.id.btn_add_attachment);
        btnVoiceInput = findViewById(R.id.btn_voice_input);
        btnSend = findViewById(R.id.btn_send);
        etMessageInput = findViewById(R.id.et_message_input);
        scrollView = findViewById(R.id.scroll_view);
        staticTypingIndicator = findViewById(R.id.layout_static_typing_indicator);

        if (tvTitle != null) {
            tvTitle.setText(R.string.ai_chatbot_title);
        }

        if (staticTypingIndicator != null) {
            staticTypingIndicator.setVisibility(View.GONE);
        }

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
                    if (child instanceof LinearLayout && child.getBackground() == null) {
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
            String prompt = "";
            if (v instanceof Chip) {
                prompt = ((Chip) v).getText().toString();
            } else if (v instanceof TextView) {
                prompt = ((TextView) v).getText().toString();
            }
            if (!TextUtils.isEmpty(prompt) && etMessageInput != null) {
                etMessageInput.setText(prompt);
                sendUserMessage();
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
        actions.add(new ChatAction("Thanh toán tiền điện EVN", R.drawable.ic_bolt, UtilityBillPaymentActivity.class, "ELEC_EVNHCMC"));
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

    private String removeAccents(String str) {
        if (str == null) return "";
        String normalized = java.text.Normalizer.normalize(str, java.text.Normalizer.Form.NFD);
        return normalized.replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .replace('đ', 'd')
                .replace('Đ', 'd')
                .toLowerCase(Locale.getDefault());
    }

    private void processBotResponse(String userPrompt) {
        String lower = userPrompt.toLowerCase(Locale.getDefault());
        String norm = removeAccents(userPrompt);
        String botReply;
        List<ChatAction> actions = new ArrayList<>();

        // 1. NẠP ĐIỆN THOẠI / THẺ CÀO / DATA
        if (lower.contains("điện thoại") || norm.contains("dien thoai") || norm.contains("nap dt") || norm.contains("the cao") || norm.contains("sdt") || lower.contains("topup") || norm.contains("viettel") || norm.contains("vinaphone") || norm.contains("mobifone") || norm.contains("data 4g")) {
            botReply = "Tôi có thể giúp bạn nạp tiền điện thoại trực tiếp vào SĐT hoặc mua thẻ cào chiết khấu cao. Nhấp chọn phím tắt bên dưới nhé!";
            actions.add(new ChatAction("Nạp tiền điện thoại ngay", R.drawable.ic_phone_iphone, UtilityServiceActivity.class, "TOPUP"));
        } 
        // 2. THANH TOÁN HÓA ĐƠN (ĐIỆN EVN, NƯỚC SAWACO, INTERNET, TRUYỀN HÌNH)
        else if (lower.contains("điện") || norm.contains("dien") || norm.contains("nuoc") || norm.contains("hoa don") || lower.contains("evn") || lower.contains("sawaco") || norm.contains("internet") || norm.contains("truyen hinh")) {
            botReply = "Tôi có thể hỗ trợ tra cứu và thanh toán tự động các hóa đơn Tiền điện EVN, Tiền nước SAWACO hoặc Internet tức thì!";
            actions.add(new ChatAction("Thanh toán tiền điện EVN", R.drawable.ic_bolt, UtilityBillPaymentActivity.class, "ELEC_EVNHCMC"));
            actions.add(new ChatAction("Thanh toán tiền nước SAWACO", R.drawable.ic_water_drop, UtilityBillPaymentActivity.class, "WATER_SAWACO"));
            actions.add(new ChatAction("Trung tâm thanh toán hóa đơn", R.drawable.ic_grid_view, CustomerUtilitiesActivity.class, null));
        } 
        // 3. CHUYỂN TIỀN / CHUYỂN KHOẢN / NAPAS 24/7 / QR CODE
        else if (lower.contains("chuyển") || norm.contains("chuyen tien") || norm.contains("chuyen khoan") || norm.contains("noi bo") || norm.contains("napas") || norm.contains("chuyen") || norm.contains("qr")) {
            botReply = "Dịch vụ chuyển tiền TDT Bank hoạt động 24/7 với 0% phí giao dịch. Bạn muốn chọn hình thức chuyển tiền nào?";
            actions.add(new ChatAction("Chuyển tiền nội bộ TDT Bank", R.drawable.ic_sync_alt, InternalTransferActivity.class, null));
            actions.add(new ChatAction("Chuyển liên ngân hàng Napas 24/7", R.drawable.ic_account_balance, InterbankTransferActivity.class, null));
        } 
        // 4. NẠP / RÚT TIỀN / CÂY ATM / RÚT TIỀN MẶT
        else if (lower.contains("nạp tiền") || norm.contains("nap tien") || norm.contains("rut tien") || norm.contains("nap rut") || norm.contains("gui tien")) {
            botReply = "Bạn có thể thực hiện Nạp / Rút tiền trực tuyến hoặc đến cây ATM TDT Bank gần nhất để rút tiền mặt không dùng thẻ.";
            actions.add(new ChatAction("Nạp / Rút tiền trực tuyến", R.drawable.ic_swap_vert, CashTransactionActivity.class, "DEPOSIT"));
            actions.add(new ChatAction("Tìm vị trí ATM / Chi nhánh", R.drawable.ic_location_on, CustomerBranchMapActivity.class, null));
        } 
        // 5. LỊCH SỬ GIAO DỊCH / SAO KÊ / THU CHI / BÁO CÁO CHI TIÊU
        else if (lower.contains("lịch sử") || norm.contains("lich su") || norm.contains("giao dich") || norm.contains("sao ke") || norm.contains("chi tieu") || norm.contains("thu chi") || norm.contains("bien dong")) {
            botReply = "Dưới đây là phím tắt giúp bạn kiểm tra toàn bộ lịch sử biến động số dư và báo cáo chi tiêu tháng này:";
            actions.add(new ChatAction("Xem lịch sử giao dịch", R.drawable.ic_bar_chart, TransactionHistoryActivity.class, null));
        } 
        // 6. ĐẶT VÉ MÁY BAY / KHÁCH SẠN / PHIM / MUA SẮM E-COMMERCE
        else if (norm.contains("ve may bay") || norm.contains("may bay") || norm.contains("khach san") || norm.contains("ve xem phim") || norm.contains("mua sam") || norm.contains("cgv") || norm.contains("vietjet")) {
            botReply = "Dịch vụ TDT Sovereign Utilities hỗ trợ đặt vé máy bay, phòng khách sạn, vé xem phim CGV và mua sắm ưu đãi hoàn tiền!";
            actions.add(new ChatAction("Đặt vé máy bay & Khách sạn", R.drawable.ic_flight, UtilityServiceActivity.class, "FLIGHT"));
            actions.add(new ChatAction("Khám phá tiện ích sống", R.drawable.ic_grid_view, CustomerUtilitiesActivity.class, null));
        } 
        // 7. THẺ ATM / HẠN MỨC GIAO DỊCH / ĐỔI HẠN MỨC THẺ
        else if (lower.contains("hạn mức") || norm.contains("han muc") || norm.contains("doi han muc") || norm.contains("han muc the") || norm.contains("the")) {
            botReply = "Hạn mức giao dịch chuyển tiền mặc định của tài khoản TDT Bank Sovereign lên đến 500,000,000 VNĐ/ngày. Bạn có thể xem chi tiết và thay đổi hạn mức tại trang Quản lý Tài khoản:";
            actions.add(new ChatAction("Quản lý hạn mức & tài khoản", R.drawable.ic_account_balance_wallet, CustomerAccountsActivity.class, null));
        } 
        // 8. KHÓA THẺ KHẨN CẤP / MÃ PIN / CẤP LAI PIN
        else if (lower.contains("mã pin") || norm.contains("ma pin") || norm.contains("khoa the") || norm.contains("mo the") || norm.contains("mat the") || norm.contains("nuot the")) {
            botReply = "Nếu bị khóa thẻ hoặc nuốt thẻ ATM khẩn cấp, vui lòng gọi ngay Hotline 1900 6868 hoặc quản lý trạng thái bảo mật tài khoản:";
            actions.add(new ChatAction("Cập nhật thông tin hồ sơ & bảo mật", R.drawable.ic_edit, EditProfileActivity.class, null));
        } 
        // 9. TIẾT KIỆM / LÃI SUẤT TIẾT KIỆM / MỞ SỔ TIẾT KIỆM
        else if (lower.contains("lãi suất") || norm.contains("lai suat") || norm.contains("tiet kiem") || norm.contains("gui tiet kiem") || norm.contains("so tiet kiem")) {
            botReply = "Lãi suất Tiết kiệm TDT Plus hiện tại lên tới 6.8%/năm! Bạn có thể gửi tiết kiệm online hoặc xem chi tiết tài khoản tiết kiệm của mình:";
            actions.add(new ChatAction("Quản lý tài khoản tiết kiệm", R.drawable.ic_savings, CustomerAccountsActivity.class, null));
        } 
        // 10. KHOẢN VAY THẾ CHẤP / VAY MUA NHÀ / LỊCH TRẢ NỢ
        else if (lower.contains("vay") || norm.contains("the chap") || norm.contains("khoan vay") || norm.contains("tra no") || norm.contains("lich tra no")) {
            botReply = "TDT Bank Sovereign hỗ trợ các gói vay mua nhà thế chấp lãi suất ưu đãi 9.8%/năm. Bạn có thể tra cứu lịch trả nợ và số dư khoản vay:";
            actions.add(new ChatAction("Quản lý khoản vay thế chấp", R.drawable.ic_account_balance_wallet, CustomerAccountsActivity.class, null));
        } 
        // 11. SỐ DƯ / SỐ TÀI KHOẢN (STK) / TÀI KHOẢN
        else if (lower.contains("số dư") || norm.contains("so du") || norm.contains("tai khoan") || norm.contains("stk") || norm.contains("kiem tra so du")) {
            botReply = "Bạn muốn kiểm tra số dư và thông tin chi tiết các tài khoản (Thanh toán Checking, Tiết kiệm Saving, Vay Mortgage)? Vui lòng nhấp bên dưới:";
            actions.add(new ChatAction("Quản lý danh sách tài khoản", R.drawable.ic_account_balance_wallet, CustomerAccountsActivity.class, null));
        } 
        // 12. eKYC / XÁC THỰC KHUÔN MẶT / SINH TRẮC HỌC
        else if (lower.contains("ekyc") || norm.contains("xac thuc khuon mat") || norm.contains("sinh trac") || norm.contains("face id")) {
            botReply = "Theo quy định NHNN, giao dịch trên 10 triệu đồng cần xác thực sinh trắc học eKYC khuôn mặt. Bạn có thể thực hiện eKYC ngay:";
            actions.add(new ChatAction("Thực hiện eKYC khuôn mặt", R.drawable.ic_face, CustomerEkycFaceActivity.class, null));
        } 
        // 13. ĐỔI MẬT KHẨU / TÊN ĐĂNG NHẬP / MẬT KHẨU
        else if (lower.contains("đổi mật khẩu") || norm.contains("doi mat khau") || norm.contains("quen mat khau") || norm.contains("mat khau")) {
            botReply = "Để đổi mật khẩu bảo mật hoặc khôi phục tài khoản, bạn vui lòng truy cập tính năng Quản lý Bảo mật:";
            actions.add(new ChatAction("Đổi mật khẩu tài khoản", R.drawable.ic_lock, ChangePasswordActivity.class, null));
            actions.add(new ChatAction("Cập nhật thông tin hồ sơ", R.drawable.ic_edit, EditProfileActivity.class, null));
        } 
        // 14. HỒ SƠ CÁ NHÂN / ĐỔI TÊN / ĐỊA CHỈ / EMAIL / SĐT
        else if (lower.contains("hồ sơ") || norm.contains("ho so") || norm.contains("thong tin ca nhan") || norm.contains("sua ten") || norm.contains("dia chi") || norm.contains("sdt")) {
            botReply = "Để chỉnh sửa thông tin cá nhân (SĐT, Email, Địa chỉ thường trú), bạn vui lòng cập nhật tại trang Hồ sơ:";
            actions.add(new ChatAction("Cập nhật thông tin hồ sơ", R.drawable.ic_edit, EditProfileActivity.class, null));
        } 
        // 15. CHI NHÁNH / CÂY ATM / ĐỊA CHỈ / BẢN ĐỒ / TỔNG ĐÀI HOTLINE
        else if (lower.contains("chi nhánh") || norm.contains("chi nhanh") || norm.contains("dia chi") || norm.contains("atm") || norm.contains("ban do") || norm.contains("o dau") || norm.contains("hotline") || norm.contains("tong dai")) {
            botReply = "TDT Bank có hơn 15 chi nhánh & cây ATM tại TP.HCM kèm Hotline 1900 6868 hỗ trợ 24/7. Bạn có thể xem chỉ đường GPS gần nhất:";
            actions.add(new ChatAction("Mở bản đồ chi nhánh & ATM", R.drawable.ic_location_on, CustomerBranchMapActivity.class, null));
        } 
        // 16. HỘI VIÊN VIP / PHÍ DỊCH VỤ / ƯU ĐÃI LOYALTY
        else if (norm.contains("vip") || norm.contains("hoi vien") || norm.contains("khuyen mai") || norm.contains("phi") || norm.contains("bieu phi")) {
            botReply = "TDT Bank Sovereign MIỄN 100% PHÍ giao dịch cho Khách hàng! Bạn đang sở hữu hạng hội viên ★ VIP Sovereign Member với đặc quyền riêng.";
            actions.add(new ChatAction("Xem thông tin hồ sơ VIP", R.drawable.ic_person, CustomerProfileActivity.class, null));
        } 
        // 17. CHÀO HỎI / CẢM ƠN / HỎI GIÚP ĐỠ
        else if (lower.contains("chào") || norm.contains("chao") || norm.contains("hello") || norm.contains("hi") || norm.contains("giup") || norm.contains("cam on")) {
            botReply = "Xin chào! Tôi là Trợ lý AI TDT Bank Sovereign. Tôi có thể giúp bạn kiểm tra số dư, chuyển tiền, nạp ĐT hay thanh toán hóa đơn!";
            actions.add(new ChatAction("Nạp tiền điện thoại", R.drawable.ic_phone_iphone, UtilityServiceActivity.class, "TOPUP"));
            actions.add(new ChatAction("Thanh toán tiền điện EVN", R.drawable.ic_bolt, UtilityBillPaymentActivity.class, "ELEC_EVNHCMC"));
            actions.add(new ChatAction("Xem lịch sử giao dịch", R.drawable.ic_bar_chart, TransactionHistoryActivity.class, null));
        } 
        // 18. CÂU HỎI BÊN NGOÀI NGÂN HÀNG (OUT OF DOMAIN)
        else {
            botReply = "Tôi là Trợ lý ảo AI chuyên biệt về dịch vụ Tài chính & Ngân hàng TDT Bank Sovereign. Tôi chưa thể hỗ trợ các thông tin ngoài lĩnh vực tài chính.\n\nBạn vui lòng hỏi tôi về các dịch vụ như: Kiểm tra số dư, Chuyển tiền, Thanh toán hóa đơn, Lãi suất tiết kiệm hay Chi nhánh ATM gần nhất nhé!";
            actions.add(new ChatAction("Thanh toán tiền điện EVN", R.drawable.ic_bolt, UtilityBillPaymentActivity.class, "ELEC_EVNHCMC"));
            actions.add(new ChatAction("Nạp tiền điện thoại", R.drawable.ic_phone_iphone, UtilityServiceActivity.class, "TOPUP"));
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
        String norm = removeAccents(text);
        if (lower.contains("điện thoại") || norm.contains("topup")) {
            actions.add(new ChatAction("Nạp tiền điện thoại ngay", R.drawable.ic_phone_iphone, UtilityServiceActivity.class, "TOPUP"));
        } else if (lower.contains("điện") || norm.contains("nuoc")) {
            actions.add(new ChatAction("Thanh toán tiền điện/nước", R.drawable.ic_bolt, UtilityBillPaymentActivity.class, "ELEC_EVNHCMC"));
        } else if (lower.contains("lịch sử") || norm.contains("giao dich")) {
            actions.add(new ChatAction("Xem lịch sử giao dịch", R.drawable.ic_bar_chart, TransactionHistoryActivity.class, null));
        } else if (lower.contains("chi nhánh") || norm.contains("atm")) {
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
                        intent.putExtra(UtilityBillPaymentActivity.EXTRA_SERVICE_ID, action.getExtraType());
                        intent.putExtra(UtilityServiceActivity.EXTRA_CATEGORY, action.getExtraType());
                        intent.putExtra(CashTransactionActivity.EXTRA_TYPE, action.getExtraType());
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

        LinearLayout typingRow = new LinearLayout(this);
        typingRow.setTag("TYPING_INDICATOR");
        typingRow.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        typingRow.setOrientation(LinearLayout.HORIZONTAL);
        typingRow.setGravity(android.view.Gravity.START);
        typingRow.setPadding(0, 12, 0, 0);

        TextView tvTyping = new TextView(this);
        tvTyping.setText("🤖 TDT Sovereign Bot đang suy nghĩ...");
        tvTyping.setTextColor(getResources().getColor(R.color.tdt_text_secondary));
        tvTyping.setTextSize(12);

        typingRow.addView(tvTyping);
        messagesContainer.addView(typingRow);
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
