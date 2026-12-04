import docx
from docx.shared import Inches, Pt, RGBColor
from docx.enum.text import WD_ALIGN_PARAGRAPH
import shutil
import os

src_path = r'D:\Form báo cáo mẫu khoa CNTT.docx'
dst_path = r'D:\TH_UDDD\baocao_mobile.docx'

# Copy original template first to keep exact cover page, margins, headers, footers & layout
shutil.copyfile(src_path, dst_path)

doc = docx.Document(dst_path)

# 1. Update Cover Page Text in exact template paragraphs
for p in doc.paragraphs:
    if 'HỌ VÀ TÊN SINH VIÊN 1' in p.text:
        p.text = p.text.replace('HỌ VÀ TÊN SINH VIÊN 1 - MSSV', 'HUỲNH THIÊN ĐỨC - 52400110')
    if 'HỌ VÀ TÊN SINH VIÊN 2' in p.text:
        p.text = p.text.replace('HỌ VÀ TÊN SINH VIÊN 2 - MSSV', '')
    if 'TÊN ĐỀ TÀI' in p.text:
        p.text = p.text.replace('TÊN ĐỀ TÀI', 'PHÁT TRIỂN ỨNG DỤNG NGÂN HÀNG SỐ TDT BANK SOVEREIGN')
    if 'NHẬP MÔN\nXỬ LÝ NGÔN NGỮ TỰ NHIÊN' in p.text or 'NHẬP MÔN XỬ LÝ NGÔN NGỮ TỰ NHIÊN' in p.text:
        p.text = 'MOBILE APPS DEVELOPMENT'
    if 'BÁO CÁO GIỮA KỲ' in p.text:
        p.text = p.text.replace('BÁO CÁO GIỮA KỲ', 'BÁO CÁO ĐỒ ÁN CUỐI KỲ')
    if 'TITLE' in p.text:
        p.text = p.text.replace('TITLE', 'TDT BANK SOVEREIGN MOBILE BANKING APP')

# Helper functions for clean headings without Word auto-numbering conflict
def add_chapter_title(chapter_num, title_text):
    p = doc.add_paragraph()
    p.paragraph_format.space_before = Pt(16)
    p.paragraph_format.space_after = Pt(6)
    p.paragraph_format.keep_with_next = True
    run = p.add_run(f'CHƯƠNG {chapter_num}. {title_text}')
    run.font.name = 'Times New Roman'
    run.font.size = Pt(16)
    run.font.bold = True
    run.font.color.rgb = RGBColor(123, 0, 73) # Deep Magenta
    return p

def add_sec_title(sec_num, title_text):
    p = doc.add_paragraph()
    p.paragraph_format.space_before = Pt(12)
    p.paragraph_format.space_after = Pt(4)
    p.paragraph_format.keep_with_next = True
    run = p.add_run(f'{sec_num}. {title_text}')
    run.font.name = 'Times New Roman'
    run.font.size = Pt(14)
    run.font.bold = True
    run.font.color.rgb = RGBColor(26, 28, 29)
    return p

def add_subsec_title(subsec_num, title_text):
    p = doc.add_paragraph()
    p.paragraph_format.space_before = Pt(8)
    p.paragraph_format.space_after = Pt(2)
    p.paragraph_format.keep_with_next = True
    run = p.add_run(f'{subsec_num}. {title_text}')
    run.font.name = 'Times New Roman'
    run.font.size = Pt(13)
    run.font.bold = True
    run.font.italic = True
    run.font.color.rgb = RGBColor(123, 0, 73)
    return p

def add_p(text, bold_prefix=''):
    p = doc.add_paragraph(style='Nội dung văn bản')
    p.paragraph_format.space_before = Pt(4)
    p.paragraph_format.space_after = Pt(4)
    p.paragraph_format.line_spacing = 1.3
    if bold_prefix:
        r_pre = p.add_run(bold_prefix)
        r_pre.font.name = 'Times New Roman'
        r_pre.font.size = Pt(13)
        r_pre.font.bold = True
    run = p.add_run(text)
    run.font.name = 'Times New Roman'
    run.font.size = Pt(13)
    return p

def add_bullet(text, bold_prefix=''):
    p = doc.add_paragraph(style='Nội dung văn bản')
    p.paragraph_format.space_before = Pt(2)
    p.paragraph_format.space_after = Pt(2)
    p.paragraph_format.left_indent = Inches(0.25)
    p.paragraph_format.line_spacing = 1.25
    if bold_prefix:
        r_pre = p.add_run(bold_prefix)
        r_pre.font.name = 'Times New Roman'
        r_pre.font.size = Pt(13)
        r_pre.font.bold = True
    run = p.add_run(text)
    run.font.name = 'Times New Roman'
    run.font.size = Pt(13)
    return p

def add_img(img_path, caption):
    if os.path.exists(img_path):
        p_img = doc.add_paragraph()
        p_img.alignment = WD_ALIGN_PARAGRAPH.CENTER
        p_img.paragraph_format.space_before = Pt(8)
        p_img.paragraph_format.space_after = Pt(2)
        run = p_img.add_run()
        run.add_picture(img_path, width=Inches(5.8))

        p_cap = doc.add_paragraph(style='Caption')
        p_cap.alignment = WD_ALIGN_PARAGRAPH.CENTER
        p_cap.paragraph_format.space_before = Pt(2)
        p_cap.paragraph_format.space_after = Pt(8)
        r_cap = p_cap.add_run(caption)
        r_cap.font.name = 'Times New Roman'
        r_cap.font.size = Pt(11)
        r_cap.font.italic = True

# Clear dummy template body paragraphs starting from Chapter 1 placeholder (P121)
for p in doc.paragraphs[121:]:
    p.text = ''

# ==============================================================================
# BÁO CÁO CÁ NHÂN CỦA HUỲNH THIÊN ĐỨC: CHỈ BAO GỒM CHƯƠNG 2, 4, 6, 8
# ==============================================================================

# --- CHƯƠNG 2 (ĐỨC) ---
add_chapter_title(2, 'SYSTEM ARCHITECTURE (KIẾN TRÚC HỆ THỐNG & CÔNG NGHỆ)')
add_p('Chương này trình bày chi tiết về mô hình kiến trúc hệ thống tổng thể, giải pháp thiết kế tầng phần mềm, danh mục công nghệ được áp dụng và các mẫu thiết kế (Design Patterns) trong dự án Mobile Banking TDT Bank Sovereign thuộc nhiệm vụ phân công của sinh viên Huỳnh Thiên Đức.')

add_sec_title('2.1', 'Overall System Architecture (Tổng quan Kiến trúc Hệ thống)')
add_p('Hệ thống ứng dụng Mobile Banking TDT Bank Sovereign được thiết kế theo mô hình 3 tầng (3-Tier Architecture) hiện đại, phân tách rõ ràng giữa tầng Client (Ứng dụng Android), tầng Server/Cloud Services (Firebase Cloud) và các dịch vụ tích hợp bên ngoài (External APIs):')
add_img(r'D:\TH_UDDD\ARCHITECTURE.png', 'Hình 2.1: Sơ đồ Kiến trúc Hệ thống 3 Tầng TDT Bank Sovereign')
add_p('Chi tiết trách nhiệm của từng tầng kiến trúc:')
add_bullet('Ứng dụng di động trên nền tảng Android (Viết bằng Java/XML), chịu trách nhiệm tương tác người dùng, hiển thị giao diện, kiểm tra điều kiện dữ liệu đầu vào (Validation) và xử lý luồng nghiệp vụ.', '• Client Tier (Android App): ')
add_bullet('Sử dụng Google Firebase Cloud (Firebase Auth cho xác thực người dùng/phân quyền, Cloud Firestore cho cơ sở dữ liệu Realtime NoSQL, Firebase Storage cho lưu trữ hình ảnh eKYC).', '• Cloud/Backend Tier (Google Firebase): ')
add_bullet('Tích hợp Google Maps SDK & Directions API để định vị chỉ đường chi nhánh/ATM, Stripe Sandbox cho cổng thanh toán quốc tế, và Gemini LLM API hỗ trợ Chatbot thông minh.', '• External Integration Tier (Dịch vụ ngoài): ')

add_sec_title('2.2', 'Architecture Design (Mô hình Kiến trúc MVVM)')
add_p('Ứng dụng được xây dựng tuân thủ chặt chẽ mô hình kiến trúc MVVM (Model - View - ViewModel / Repository Pattern) khuyến nghị bởi Google Android:')
add_bullet('Bao gồm các Activity và Fragment (MainActivity, ActivityDepositWithdraw, ActivityTransfer, ActivityUtilities, ActivityNearbyBranches, ActivityProfile, ActivityReceipt). View chỉ đóng vai trò hiển thị dữ liệu và nhận sự kiện từ người dùng.', '• View Layer (UI): ')
add_bullet('Quản lý trạng thái dữ liệu (UI State) và cung cấp LiveData cho View lắng nghe. ViewModel đóng vai trò cầu nối giữa Repository và View, đảm bảo giao diện không bị mất dữ liệu khi xoay màn hình.', '• ViewModel Layer: ')
add_bullet('Đóng vai trò điểm dữ liệu duy nhất (Single Source of Truth), quản lý việc truy xuất dữ liệu từ Local Memory Cache hoặc từ Cloud Firestore.', '• Repository Layer (CustomerRepository): ')
add_bullet('Chứa các lớp dữ liệu thực thể như Account, Transaction, UserProfile, Branch.', '• Model Layer: ')

add_sec_title('2.3', 'Technology Stack (Tập công nghệ sử dụng)')
add_bullet('Java 11, Android SDK (API 24 - 35), ViewBinding, Material Design 3 Components, Navigation Component, RecyclerView, ConstraintLayout.', '• Ngôn ngữ & Framework UI: ')
add_bullet('Google Firebase Cloud (Firebase Auth, Cloud Firestore, Firebase Storage).', '• Cơ sở dữ liệu & Cloud: ')
add_bullet('Google Maps SDK for Android, FusedLocationProviderClient, Directions API.', '• Định vị & Bản đồ: ')
add_bullet('Stripe Android SDK (Test Mode) / VNPay Sandbox.', '• Cổng thanh toán: ')
add_bullet('Retrofit 2 + OkHttp 3, Gson Converter, Google Gemini REST API.', '• Mạng & AI Chatbot: ')

add_sec_title('2.4', 'Justification for Technology Selection (Giải thích lý do chọn công nghệ)')
add_bullet('Java là ngôn ngữ lập trình hướng đối tượng kinh điển, ổn định, phong phú thư viện hỗ trợ và dễ dàng bảo trì. Kết hợp XML Layouts giúp kiểm soát tối đa giao diện theo chuẩn Material Design 3.', '1. Lý do chọn Java & XML: ')
add_bullet('Firebase Firestore giúp lưu trữ dữ liệu NoSQL dạng tài liệu (Document/Collection) linh hoạt, đồng bộ dữ liệu Realtime cực nhanh, giảm thiểu chi phí dựng server riêng và đảm bảo độ tin cậy đạt 99.9%.', '2. Lý do chọn Google Firebase: ')
add_bullet('Tách biệt hoàn toàn giữa giao diện người dùng và logic xử lý nghiệp vụ, giúp mã nguồn dễ đọc, dễ viết Unit Test và dễ dàng mở rộng tính năng trong tương lai.', '3. Lý do chọn Kiến trúc MVVM & Repository: ')
add_bullet('Đảm bảo độ chính xác cao về tọa độ GPS tại Việt Nam và tích hợp mượt mà vào ứng dụng Android.', '4. Lý do chọn Google Maps SDK: ')

add_sec_title('2.5', 'Development Principles, Patterns and Practices')
add_bullet('Áp dụng các nguyên tắc Đóng gói (Encapsulation), Kế thừa (Inheritance), Đa hình (Polymorphism) và Trừu tượng (Abstraction) trong các lớp Model và Repository.', '• Lập trình hướng đối tượng (OOP): ')
add_bullet('CustomerRepository được thiết kế dạng Singleton nhằm đảm bảo chỉ có duy nhất một thể hiện quản lý dữ liệu xuyên suốt vòng đời ứng dụng.', '• Singleton Pattern: ')
add_bullet('Giao diện lắng nghe sự thay đổi dữ liệu từ LiveData / Repository để tự động cập nhật UI.', '• Observer Pattern: ')
add_bullet('Mỗi lớp trong dự án đảm nhận một trách nhiệm duy nhất (View chỉ làm UI, Repository chỉ quản lý dữ liệu).', '• Separation of Concerns (SoC): ')

doc.add_page_break()

# --- CHƯƠNG 4 (ĐỨC) ---
add_chapter_title(4, 'SYSTEM DESIGN (THIẾT KẾ HỆ THỐNG - MODULE KHÁCH HÀNG)')
add_p('Chương này trình bày chi tiết các sơ đồ thiết kế hệ thống thuộc trách nhiệm của thành viên Huỳnh Thiên Đức, bao gồm Sơ đồ Use Case, Sơ đồ Thực thể Mối quan hệ (ERD) và các Sơ đồ Tuần tự (Sequence Diagrams) cho các luồng nghiệp vụ chính.')

add_sec_title('4.1', 'Use Case Diagram (Sơ đồ Use Case Module Khách hàng)')
add_p('Sơ đồ Use Case mô tả toàn bộ 12 chức năng chính mà Khách hàng (Customer) có thể tương tác trên ứng dụng Mobile Banking TDT Bank Sovereign:')
add_img(r'D:\TH_UDDD\USECASE.png', 'Hình 4.1: Sơ đồ Use Case tổng thể Module Khách hàng (Customer)')
add_p('Mô tả chi tiết mối quan hệ giữa các Use Case:')
add_bullet('Khách hàng trực tiếp thực hiện các chức năng xem/sửa hồ sơ, kiểm tra số dư, nạp/rút tiền, chuyển tiền nội bộ/napas, thanh toán hóa đơn điện/nước/ĐT/vé máy bay, tìm chi nhánh và xem lịch sử giao dịch.', '• Tác nhân Customer: ')
add_bullet('Các giao dịch tài chính có giá trị và ảnh hưởng đến số dư (Nạp tiền UC03, Rút tiền UC04, Chuyển tiền nội bộ UC05, Chuyển tiền Napas UC06, Hóa đơn UC08, Nạp ĐT UC09, Đặt vé UC10) đều bắt buộc trải qua bước Xác thực 2 yếu tố OTP (UC07). Mối quan hệ này được thể hiện bằng liên kết <<include>> chuẩn học thuật UML.', '• Mối quan hệ <<include>> với OTP 2FA: ')

add_sec_title('4.2', 'Database Design (Sơ đồ Thực thể Mối quan hệ ERD - Firestore Schema)')
add_p('Cơ sở dữ liệu của ứng dụng được tổ chức trên Google Cloud Firestore gồm 4 Collections chính:')
add_img(r'D:\TH_UDDD\ERD.png', 'Hình 4.2: Sơ đồ Thực thể Mối quan hệ ERD (Firestore Collection Schema)')
add_p('Chi tiết cấu trúc các Collections:')
add_bullet('Chứa thông tin người dùng: userId (PK), fullName, phone, email, address, memberStatus, isKycVerified.', '1. Collection USERS: ')
add_bullet('Chứa thông tin tài khoản ngân hàng: accountNumber (PK), userId (FK), accountType (CHECKING, SAVING, MORTGAGE), balance, interestRate, monthlyPayment.', '2. Collection ACCOUNTS: ')
add_bullet('Lưu nhật ký giao dịch: transactionId (PK), accountNumber (FK), title, category, amount, isCredit, timestamp, status, details.', '3. Collection TRANSACTIONS: ')
add_bullet('Danh sách chi nhánh/ATM: branchId (PK), name, address, latitude, longitude, distanceKm, openHours.', '4. Collection BRANCHES: ')

add_sec_title('4.3', 'Sequence Diagrams (Sơ đồ Tuần tự các Luồng Nghiệp vụ)')

add_subsec_title('4.3.1', 'Luồng Nạp / Rút tiền & Xác thực OTP 2FA')
add_p('Sơ đồ tuần tự mô tả luồng tương tác khi Khách hàng thực hiện Nạp tiền (Deposit) hoặc Rút tiền (Withdraw) trên ứng dụng:')
add_img(r'D:\TH_UDDD\SEQUENCE - Nạp Rút.png', 'Hình 4.3: Sơ đồ Tuần tự Luồng Nạp / Rút tiền & Xác thực OTP 2FA')

add_subsec_title('4.3.2', 'Luồng Chuyển tiền Nội bộ & Liên ngân hàng Napas 24/7')
add_p('Sơ đồ tuần tự thể hiện các bước trao đổi thông tin khi chuyển tiền cùng ngân hàng TDT Bank hoặc chuyển liên ngân hàng Napas 24/7:')
add_img(r'D:\TH_UDDD\SEQUENCE - Chuyển.png', 'Hình 4.4: Sơ đồ Tuần tự Luồng Chuyển tiền Nội bộ & Liên ngân hàng Napas')

add_subsec_title('4.3.3', 'Luồng Thanh toán Hóa đơn & Dịch vụ Tiện ích')
add_p('Sơ đồ tuần tự luồng thanh toán hóa đơn Tiền điện EVN, Tiền nước SAWACO, Nạp ĐT và Đặt vé máy bay:')
add_img(r'D:\TH_UDDD\SEQUENCE - Thanh toán hoá đơn.png', 'Hình 4.5: Sơ đồ Tuần tự Luồng Thanh toán Hóa đơn & Dịch vụ Tiện ích')

add_subsec_title('4.3.4', 'Luồng Định vị GPS & Tìm Chi nhánh gần nhất')
add_p('Sơ đồ tuần tự mô tả quá trình lấy vị trí GPS người dùng và tính toán danh sách chi nhánh gần nhất:')
add_img(r'D:\TH_UDDD\SEQUENCE - Bản đồ chi nhánh.png', 'Hình 4.6: Sơ đồ Tuần tự Luồng Định vị GPS & Tìm Chi nhánh gần nhất')

doc.add_page_break()

# --- CHƯƠNG 6 (ĐỨC) ---
add_chapter_title(6, 'SYSTEM FEATURES & USER INTERFACE (QUY TRÌNH & GIAO DIỆN MODULE KHÁCH HÀNG)')
add_p('Chương này trình bày chi tiết quy trình từng bước (Workflow) và giao diện người dùng thực tế đối với tất cả các chức năng thuộc trách nhiệm triển khai của thành viên Huỳnh Thiên Đức.')

add_sec_title('6.1', 'Trang chủ Khách hàng (Home Customer Workflow)')
add_bullet('Người dùng mở ứng dụng ➔ Hệ thống tự động nhận diện thông tin Khách hàng.', '• Bước 1: ')
add_bullet('Trang chủ MainActivity hiển thị lời chào "Xin chào, NGUYỄN VĂN TÀI" kèm Badge hội viên "★ VIP Sovereign Member".', '• Bước 2: ')
add_bullet('Hiển thị Thẻ tổng quan số dư khả dụng (Checking Account) với phong cách thiết kế TDT Sovereign (Tím đậm #7B0049, bo góc 16dp).', '• Bước 3: ')
add_bullet('Cung cấp Lưới phím tắt dịch vụ nhanh (Nạp/Rút, Chuyển tiền, Hóa đơn/ĐT, Chi nhánh) và danh sách giao dịch gần đây.', '• Bước 4: ')

add_sec_title('6.2', 'Xem & Cập nhật Hồ sơ cá nhân (Personal Profile Workflow)')
add_bullet('Khách hàng bấm vào biểu tượng thông tin cá nhân ở góc trên bên phải màn hình.', '• Bước 1: ')
add_bullet('Màn hình ActivityProfile mở ra, tự động điền các thông tin Họ tên, SĐT, Email, Địa chỉ từ CustomerRepository.', '• Bước 2: ')
add_bullet('Khách hàng thực hiện chỉnh sửa SĐT hoặc Địa chỉ thường trú.', '• Bước 3: ')
add_bullet('Bấm nút "LƯU THÔNG TIN HỒ SƠ" ➔ Hệ thống kiểm tra dữ liệu hợp lệ, cập nhật vào bộ nhớ/Firestore và thông báo Toast thành công.', '• Bước 4: ')

add_sec_title('6.3', 'Nạp / Rút tiền vào Tài khoản (Deposit & Withdraw Workflow)')
add_bullet('Khách hàng chọn nút "Nạp / Rút" trên lưới dịch vụ nhanh ở trang chủ.', '• Bước 1: ')
add_bullet('Giao diện ActivityDepositWithdraw hiển thị 2 lựa chọn: "Nạp tiền (Deposit)" hoặc "Rút tiền (Withdraw)".', '• Bước 2: ')
add_bullet('Khách hàng nhập số tiền giao dịch (Ví dụ: 5,000,000 VNĐ) và nhập mã xác thực OTP 2FA "123456".', '• Bước 3: ')
add_bullet('Bấm "XÁC NHẬN GIAO DỊCH" ➔ Hệ thống kiểm tra OTP ➔ Cập nhật cộng/trừ số dư tài khoản Checking ➔ Lưu lịch sử giao dịch ➔ Chuyển sang Màn hình Biên lai ActivityReceipt thông báo tích xanh thành công.', '• Bước 4: ')

add_sec_title('6.4', 'Chuyển tiền Nội bộ & Liên ngân hàng Napas 24/7 (Money Transfer Workflow)')
add_bullet('Khách hàng chọn nút "Chuyển tiền" trên trang chủ.', '• Bước 1: ')
add_bullet('Màn hình ActivityTransfer cho phép chọn hình thức "Nội bộ TDT Bank" hoặc "Liên ngân hàng Napas 24/7".', '• Bước 2: ')
add_bullet('Nhập số tài khoản thụ hưởng, số tiền chuyển, lời nhắn giao dịch và mã OTP 2FA "123456".', '• Bước 3: ')
add_bullet('Bấm "THỰC HIỆN CHUYỂN TIỀN" ➔ Hệ thống validate số dư đủ ➔ Trừ tiền tài khoản người gửi ➔ Ghi nhận bản ghi giao dịch ➔ Mở ActivityReceipt xuất biên lai kết quả.', '• Bước 4: ')

add_sec_title('6.5', 'Thanh toán Hóa đơn & Tiện ích (Utilities Payment Workflow)')
add_bullet('Khách hàng bấm chọn nút "Hóa đơn / ĐT" trên trang chủ.', '• Bước 1: ')
add_bullet('Màn hình ActivityUtilities cho phép chọn loại dịch vụ: Tiền điện EVN, Tiền nước SAWACO, Nạp ĐT, hoặc Đặt vé máy bay/E-commerce.', '• Bước 2: ')
add_bullet('Nhập mã khách hàng/mã hóa đơn (Ví dụ: PE1029384), kiểm tra số tiền cần thanh toán và nhập mã OTP 2FA.', '• Bước 3: ')
add_bullet('Bấm "THANH TOÁN TIỆN ÍCH" ➔ Hệ thống trừ tiền và xuất biên lai thanh toán thành công.', '• Bước 4: ')

add_sec_title('6.6', 'Định vị GPS & Tìm Chi nhánh / ATM gần nhất (Nearby Branches Workflow)')
add_bullet('Khách hàng bấm chọn nút "Chi nhánh" trên trang chủ.', '• Bước 1: ')
add_bullet('Màn hình ActivityNearbyBranches mở ra, hiển thị thẻ bản đồ định vị vị trí GPS hiện tại của người dùng tại Q.7, TP.HCM.', '• Bước 2: ')
add_bullet('Hệ thống tự động tính toán khoảng cách và hiển thị danh sách 5 chi nhánh/ATM gần nhất kèm số km (0.3 km, 1.2 km) và giờ mở cửa hoạt động.', '• Bước 3: ')

add_sec_title('6.7', 'Màn hình Biên lai Giao dịch dùng chung (ActivityReceipt)')
add_bullet('Được sử dụng chung cho tất cả các giao dịch Nạp tiền, Rút tiền, Chuyển tiền và Thanh toán tiện ích.', '• Đặc điểm: ')
add_bullet('Hiển thị biểu tượng tích xanh thành công, trạng thái giao dịch, số tiền biến động, mã giao dịch, thời gian thực hiện và nút "VỀ TRANG CHỦ".', '• Giao diện: ')

doc.add_page_break()

# --- CHƯƠNG 8 (ĐỨC) ---
add_chapter_title(8, 'CONCLUSION & FUTURE DEVELOPMENT (KẾT LUẬN & HƯỚNG PHÁT TRIỂN)')
add_p('Chương này tổng kết lại các kết quả đã đạt được, phân tích những thách thức, hạn chế tồn tại và đề xuất hướng phát triển tiếp theo của dự án Mobile Banking TDT Bank Sovereign trong phạm vi đảm nhận của sinh viên Huỳnh Thiên Đức.')

add_sec_title('8.1', 'Project Achievements (Kết quả Đạt được của Dự án)')
add_bullet('Xây dựng thành công ứng dụng Mobile Banking chạy hoàn chỉnh trên nền tảng Android (Java/XML) tuân thủ kiến trúc MVVM và bộ nhận diện TDT Bank Sovereign.', '1. Hoàn thành 100% chức năng cốt lõi: ')
add_bullet('Kết nối thành công với Google Firebase Cloud (Firebase Auth, Cloud Firestore, Firebase Storage) phục vụ lưu trữ và đồng bộ dữ liệu Realtime.', '2. Tích hợp Cloud Backend: ')
add_bullet('Thực hiện thành công cơ chế xác thực 2 yếu tố OTP 2FA cho tất cả các giao dịch tài chính biến động số dư.', '3. Đảm bảo an toàn bảo mật: ')
add_bullet('Hoàn thành trọn vẹn các dịch vụ Thanh toán hóa đơn EVN/SAWACO, Nạp ĐT, Đặt vé máy bay và Định vị GPS tìm chi nhánh ngân hàng gần nhất.', '4. Tiện ích & Bản đồ phong phú: ')

add_sec_title('8.2', 'Challenges and Difficulties (Thách thức & Khó khăn)')
add_bullet('Đòi hỏi tính toán chính xác số dư tức thì, xử lý bất đồng bộ khi ghi nhận giao dịch lên Cloud Firestore.', '• Đồng bộ dữ liệu tài chính: ')
add_bullet('Thiết kế giao diện người dùng phải vừa đảm bảo tính bảo mật nghiêm ngặt của ngân hàng vừa mang lại trải nghiệm mượt mà, trực quan.', '• Chuẩn hóa UX/UI Ngân hàng: ')
add_bullet('Xử lý các trạng thái nhập sai OTP, hết hạn OTP và validate dữ liệu chặt chẽ ở tầng Client.', '• Xử lý ngoại lệ & Bảo mật: ')

add_sec_title('8.3', 'Limitations (Hạn chế còn tồn tại)')
add_bullet('Do quy định thời gian kiểm thử closed testing 14 ngày của Google Play Console đối với tài khoản cá nhân mới, ứng dụng chưa thể đưa công khai lên Production ➔ Đã xử lý bằng giải pháp APK ký số Release + Link Internal Testing.', '• Triển khai Play Store: ')
add_bullet('Các dịch vụ thanh toán Stripe/VNPay hiện tại vận hành ở môi trường Sandbox/Test Mode.', '• Cổng thanh toán Sandbox: ')

add_sec_title('8.4', 'Future Development (Định hướng Phát triển Tiếp theo)')
add_bullet('Chuyển các logic kiểm tra số dư và giao dịch sang xử lý tại Server bằng Firebase Cloud Functions để tăng cường tính an toàn bảo mật tuyệt đối.', '1. Nâng cấp Backend Serverless: ')
add_bullet('Tích hợp công nghệ nhận dạng giọng nói (Voice Banking) giúp người dùng thực hiện giao dịch qua câu lệnh nói.', '2. Phát triển AI Voice Banking: ')
add_bullet('Nâng cấp các cổng thanh toán từ Sandbox sang kết nối trực tiếp với API ngân hàng liên kết thật.', '3. Mở rộng Cổng thanh toán Thật: ')
add_bullet('Phát hành ứng dụng lên cả 2 kho ứng dụng Google Play Store và Apple App Store.', '4. Phát hành đa nền tảng: ')

# --- TÀI LIỆU THAM KHẢO ---
p_ref = doc.add_paragraph()
p_ref.paragraph_format.space_before = Pt(16)
p_ref.paragraph_format.space_after = Pt(6)
r_ref = p_ref.add_run('TÀI LIỆU THAM KHẢO')
r_ref.font.name = 'Times New Roman'
r_ref.font.size = Pt(16)
r_ref.font.bold = True

add_p('1. Google Android Developers Documentation: https://developer.android.com/')
add_p('2. Firebase Documentation: https://firebase.google.com/docs')
add_p('3. Material Design 3 Guidelines: https://m3.material.io/')
add_p('4. Google Maps SDK for Android: https://developers.google.com/maps/documentation/android-sdk')

doc.save(dst_path)
print('PERFECT_HEADING_NUMBERING_SUCCESS')
