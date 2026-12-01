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

## Danh mục tiện ích và hóa đơn T39 (bổ sung đầy đủ)

Script `seed-utility-services.js` là script riêng cho Utilities. Script chạy **DRY-RUN mặc định**, và chỉ ghi khi truyền `--apply`. Script không chạy lại root seed, không đổi Auth users, accounts, balances hoặc transactions.

Nó tạo các provider bổ sung còn thiếu trong `service_catalog` (Quà tặng, Bảo hiểm, Học phí, Truyền hình), 26 sản phẩm `utility_catalog` cho TOPUP/FLIGHT/HOTEL/MOVIE/SHOP/GIFT/INSURANCE, và ba loại hóa đơn Internet/Học phí/Truyền hình vào `orders` cho từng Customer ACTIVE có `isDemo=true`. Mỗi document chỉ được tạo nếu chưa có; không ghi đè lên document đã tồn tại.

Từ thư mục repository root:

```bash
cd firebase-seed
npm run utility-services:dry
npm run utility-services:apply
```

Mã tra cứu demo:
- Điện: `DEMO-ELECTRIC-001`
- Nước: `DEMO-WATER-001`
- Internet: `DEMO-INTERNET-001`
- Học phí: `DEMO-TUITION-001`
- Truyền hình: `DEMO-TV-001`

Các hóa đơn điện/nước T38 đã seed trước đó, không cần chạy lại script T38. T39 script không tạo điện/nước và không trừ tiền trong seed.

TOPUP/FLIGHT/HOTEL/MOVIE/SHOP/GIFT/INSURANCE đọc giá và chi tiết sản phẩm từ `utility_catalog` kết hợp `service_catalog`. Khi khách hàng xác nhận, app tạo order PAID, ledger giao dịch và trừ Checking trong cùng Firestore transaction. BILL (điện/nước/Internet/học phí/truyền hình) tra cứu order chưa thanh toán thuộc UID hiện tại, sau đó cập nhật PAID, trừ Checking và ghi ledger nguyên tử. Không gọi nhà cung cấp thật và không phát sinh thanh toán tiền thật.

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
