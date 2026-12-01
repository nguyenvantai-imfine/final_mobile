# TDT Bank – Demo Firebase Seed

Script tạo dữ liệu giả lập cho đồ án TDT Bank bằng Firebase Admin SDK. Script không chạy trong Android và không đưa Service Account Key vào APK.

## Yêu cầu

- Node.js 22 trở lên (Firebase Admin Node.js SDK hiện yêu cầu Node.js 22+ theo tài liệu Firebase).
- Firebase project `ebank-final`.
- Email/Password provider được bật trong Firebase Authentication.
- Cloud Firestore đã được tạo.
- Service Account có quyền quản trị Firebase Authentication và Cloud Firestore.

## Cài đặt cục bộ

1. Copy `.env.example` thành `.env`.
2. Đổi `DEMO_DEFAULT_PASSWORD` thành mật khẩu demo do nhóm tự chọn (ít nhất 10 ký tự).
3. Tải Service Account JSON từ Firebase Console và đặt tại `firebase-seed/serviceAccountKey.json`, hoặc đặt biến `GOOGLE_APPLICATION_CREDENTIALS` tới vị trí file key an toàn.
4. Không gửi file key, `.env` hoặc mật khẩu lên GitHub.
5. Chạy:

```bash
npm install
node seed.js
```

Lệnh trên chỉ in kế hoạch, không ghi dữ liệu. Sau khi đã xác nhận đúng project, chạy:

```bash
node seed.js --apply
```

## Bổ sung dữ liệu nhà cung cấp mô phỏng cho T35

Không cần chạy lại toàn bộ `seed.js` để bổ sung dữ liệu T35. Script riêng dưới đây chỉ tạo/cập nhật đúng **một document**: `config/payment_providers`. Script không thay đổi Firebase Authentication, hồ sơ người dùng, tài khoản, số dư hoặc lịch sử giao dịch.

Từ thư mục gốc repository, vào thư mục seed trước:

```bash
cd firebase-seed
npm run payment-demo:dry
```

Lệnh trên chỉ xem trước dữ liệu. Sau khi đã kiểm tra `.env`, Service Account và đúng Firebase project `ebank-final`, chạy:

```bash
npm run payment-demo:apply
```

Hoặc chạy trực tiếp:

```bash
node seed-payment-providers.js
node seed-payment-providers.js --apply
```

Cấu hình tạo ba kênh giả lập: TDT QR Demo, TDT Card Demo và TDT Wallet Demo. Mỗi kênh có bốn tình huống kiểm thử: SUCCESS, PENDING, FAILED và CANCELLED. Tình huống ngoài SUCCESS không ghi có vào tài khoản. Với SUCCESS, ứng dụng vẫn yêu cầu hoàn tất bước xác thực demo trước khi ghi ledger vào tài khoản Checking có `isDemo=true`.

Script dùng Firebase Admin SDK trên máy phát triển, cần Service Account có quyền ghi Firestore. Không đưa Service Account JSON hoặc `.env` vào GitHub/APK. Không cần Cloud Functions, Firebase Storage, Stripe hoặc VNPay.

## Bổ sung hóa đơn điện/nước demo cho T38

T38 dùng dữ liệu hóa đơn có sẵn trong collection canonical `orders`, không tạo collection `bills`. Script riêng tạo tối đa hai order BILL cho mỗi Customer ACTIVE có `isDemo=true`: một hóa đơn điện EVNHCMC và một hóa đơn nước SAWACO. Script chỉ **tạo document còn thiếu**, không ghi đè order hiện có, không cập nhật accounts, transactions hoặc số dư.

Từ repository root:

```bash
cd firebase-seed
npm run utility-bills:dry
npm run utility-bills:apply
```

Mã tra cứu demo dùng trong ứng dụng:

| Dịch vụ | Mã mẫu |
|---|---|
| Điện EVNHCMC | `DEMO-ELECTRIC-001` |
| Nước SAWACO | `DEMO-WATER-001` |

Mã giống nhau giữa các Customer demo nhưng repository luôn giới hạn truy vấn bằng `ownerUid` của người đăng nhập. Không tìm thấy hoặc đã thanh toán thì không thể tiếp tục. T38 thanh toán mô phỏng bằng một Firestore transaction ghép ba thay đổi: order `UNPAID/PENDING → PAID`, tài khoản Checking demo bị trừ đúng tổng tiền, và ledger `transactions/{txId}` loại `BILL` được tạo. Firestore Rules giới hạn ba thao tác này thành một cặp atomic demo payment. Đây chưa phải thanh toán điện/nước thật; T36 sẽ bổ sung OTP demo và lịch sử thanh toán.

## Bổ sung danh mục tiện ích và hóa đơn Internet cho T39

Các dịch vụ đang hiển thị trong màn hình Utilities được xử lý theo dữ liệu Firestore:

- Điện EVNHCMC, nước SAWACO và Internet TDT Net: tra cứu order BILL thuộc đúng UID, sau đó thanh toán hóa đơn.
- Nạp điện thoại: chọn nhà mạng và mệnh giá, nhập số điện thoại nhận tiền.
- Vé máy bay: chọn hãng/hành trình, ngày bay và số hành khách.
- Khách sạn: chọn phòng, ngày nhận/trả phòng, số đêm và số khách.
- Vé xem phim: chọn phim/rạp, ngày, suất chiếu và số vé.
- Mua sắm: chọn sản phẩm, số lượng và địa chỉ giao hàng.

Script `seed-utility-services.js` tạo danh mục `utility_catalog` còn thiếu và hóa đơn Internet BILL cho Customer demo. Nó chỉ tạo document còn thiếu, không ghi đè catalog/order có sẵn, không thay đổi `accounts`, `transactions` hoặc số dư.

Từ thư mục repository root, chạy:

```bash
cd firebase-seed
npm run utility-services:dry
npm run utility-services:apply
```

Dự kiến danh mục mới có 22 sản phẩm demo; số hóa đơn Internet phụ thuộc số Customer ACTIVE có `isDemo=true` tại thời điểm chạy. Mã tra cứu Internet là `DEMO-INTERNET-001`. Người dùng khác UID không thể tra cứu hóa đơn của Customer đang đăng nhập.

Mọi đơn TOPUP/FLIGHT/HOTEL/MOVIE/SHOP dùng một Firestore transaction duy nhất để tạo order PAID, tạo ledger loại tương ứng và trừ `balance` + `availableBalance` của tài khoản Checking demo. Firestore Rules đối chiếu lại item, nhà cung cấp, giá, số lượng, chi tiết theo loại tiện ích, UID sở hữu và số dư trước/sau; không cho client tự tạo đơn hoặc ledger rời. Đây là luồng mô phỏng, không gửi lệnh sang Viettel/VinaPhone, hãng bay, khách sạn, rạp chiếu hay đơn vị bán hàng thật.

## Dữ liệu được tạo

| Collection / resource | Số lượng dự kiến |
|---|---:|
| Firebase Authentication users | 14 |
| `users` | 14 |
| `accounts` | 28 |
| `transactions` | 396 |
| `orders` | 72 |
| `kyc` | 12 |
| `users/{uid}/chat_messages` | 96 |
| `loan_installments` | 48 |
| `login_lookup` | 42 |
| `account_lookup` | 24 |
| `service_catalog` | 12 |
| `branches` | 8 |
| `banks` | 8 |
| `rates` | 4 |
| `audit_logs` | 16 |
| `config` | 1 |
| **Tổng Firestore documents** | **781** |

Tất cả bản ghi đều là dữ liệu giả lập. Script không tạo OTP đang hiệu lực và không upload ảnh KYC. Bộ seed cơ sở ở bảng trên vẫn là 781 documents; script T35 bổ sung riêng 1 document `config/payment_providers`.

## Đăng nhập demo

Tất cả người dùng mới tạo bởi script dùng cùng mật khẩu được đặt trong `.env` (`DEMO_DEFAULT_PASSWORD`). Với mỗi người dùng, email, số điện thoại và mọi số tài khoản của người đó là các định danh thay thế cho **cùng một Firebase Auth UID và cùng mật khẩu**.

| Vai trò | Email | Số điện thoại | Trạng thái |
|---|---|---|---|
| Officer | `officer001@tdtbank.demo` | `0888000001` | ACTIVE |
| Officer | `officer002@tdtbank.demo` | `0888000002` | ACTIVE |
| Customer 01–11 | `customer001@tdtbank.demo` … `customer011@tdtbank.demo` | `0905000001` … `0905000011` | ACTIVE |
| Customer 12 | `customer012@tdtbank.demo` | `0905000012` | LOCKED |

Số tài khoản được tạo tuần tự từ `970000000101` trở đi. Tài khoản khách hàng có thể dùng làm định danh đăng nhập gồm Checking, Saving và Mortgage; `account_lookup` chỉ chứa Checking/Saving để tra cứu người thụ hưởng.

Với người dùng đã tồn tại trong Firebase Authentication, script giữ nguyên mật khẩu hiện tại trừ khi `RESET_DEMO_PASSWORD=true`. Chỉ bật tùy chọn reset khi nhóm thực sự muốn đổi mật khẩu của tất cả tài khoản seed.

## Tính lặp lại và lưu ý

- Document IDs được tạo ổn định, nên chạy lại sẽ ghi đè các document seed tương ứng thay vì nhân bản chúng.
- Script không xóa document cũ ngoài tập ID do script quản lý. Nếu đổi số điện thoại/số tài khoản trong dữ liệu seed, cần chủ động dọn alias cũ.
- Một người dùng LOCKED vẫn tồn tại ở Firebase Auth để ứng dụng demo có thể đăng nhập rồi đọc trạng thái hồ sơ và từ chối truy cập. Auth user không bị disable.
- Ledger có số dư đầu kỳ, `balanceBefore`, `balanceAfter` và cặp bút toán chuyển khoản ring theo `groupId`.
- Admin SDK bỏ qua Firestore Security Rules. Chỉ chạy trên project demo đã xác nhận.

## Bảo mật lookup đăng nhập

- Giữ cố định `DEMO_EMAIL_DOMAIN=tdtbank.demo`. Firestore Rules hiện chỉ cho phép tra cứu trước đăng nhập đối với email demo thuộc domain này; seed.js sẽ từ chối domain khác khi chạy `--apply`.

Ứng dụng hiện đọc `login_lookup/{phone_...}` hoặc `login_lookup/{acc_...}` trước khi xác thực Firebase Auth. Firestore Rules vì vậy chỉ cho phép `get` trực tiếp đối với document có `isDemo=true`, trạng thái ACTIVE/LOCKED và email thuộc domain demo; không cho list hoặc ghi từ client. Cách này chỉ chấp nhận được với dữ liệu giả lập. Không lưu số điện thoại, email hoặc số tài khoản thật trong collection lookup này.
