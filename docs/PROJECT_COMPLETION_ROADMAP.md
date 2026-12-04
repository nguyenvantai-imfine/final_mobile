# TDT BANK MOBILE BANKING — PROJECT COMPLETION ROADMAP & AGENT HANDOFF

> **Mục đích:** Kế hoạch điều phối để hoàn thiện toàn bộ ứng dụng Android TDT Bank từ source hiện có đến bản demo/release có thể nghiệm thu. Tài liệu dành cho Project Owner, ChatGPT Coordinator và mọi IDE/Coding Agent tiếp quản sau này.
>
> **Nguyên tắc:** Không viết lại dự án từ đầu. Tận dụng code đã có ở nhánh tích hợp và hai nhánh thành viên `huy`, `duc`; chỉ port có chọn lọc, review, chuẩn hóa và điều chỉnh theo Design System, danh sách màn hình/luồng đã được Project Owner duyệt.
>
> **Trạng thái ban đầu:** ROADMAP CREATED — các phase bên dưới là kế hoạch, không phải xác nhận rằng code đã hoàn thành.

- Repository: https://github.com/nguyenvantai-imfine/final_mobile
- Nhánh làm việc hiện tại: `feature/tv1-phase-1`
- Package: `com.example.ck_mobile`
- Android: Java 17 + Native XML Views + ViewBinding
- Backend/data hiện thấy trong source: Firebase Authentication + Cloud Firestore; backend giao dịch tin cậy chưa được xác minh.
- Tài liệu tiến độ: `docs/TV1_PROGRESS.md`
- Documentation index / active agent handoff: `docs/README.md`, `docs/T33_T34_PHASE_1_HANDOFF.md`
- Design baseline: `docs/android-ui/ANDROID_DESIGN_SYSTEM.md`
- Screen/navigation baseline: `docs/android-ui/Mobile_Banking_Screens_and_Navigation.md`
- Shared resources: `docs/android-ui/SHARED_COMPONENT_SPECIFICATION.md`

---

## Current execution snapshot — T33/T34 (2026-12-02)

**Active task:** T33 Phase 2 — Firebase Storage upload + trusted KYC registration.

- Project Owner confirmed the T33 Phase 1 Officer camera-capture flow passed all 7 manual device checks on 2026-12-02.
- Phase 2 source is now implemented on `feature/tv1-phase-1`: Android Firebase Storage upload to a private Customer-scoped path, callable `registerCustomerKyc`, strict callable payload validation, Storage metadata checks, and atomic writes to `kyc/{uid}`, `users/{uid}.kycStatus`, and `audit_logs`.
- Client Firestore Rules remain unchanged; Android cannot create/update KYC profiles or audit events directly.
- Owner-reported verification: `:app:testDebugUnitTest` and `:app:assembleDebug` both BUILD SUCCESSFUL; Functions `npm test` passed 18/18 and TypeScript compilation succeeded under Node v24.14.1. The package expects Node 22, so rerun under Node 22. `npm audit` initially reported 8 Moderate transitive `uuid` findings. The dry-run proposed Firebase Admin 14.5.1 via `--force`, but the current `firebase-functions@6.6.0` peer range ends at Admin 13.x. A narrower `uuid: ^11.1.1` npm override is now committed in `functions/package.json`, following Firebase Admin maintainer guidance. The override must still be validated locally with Node 22.23.5, `npm ls uuid`, `npm audit` and `npm test`; no clean audit is claimed yet. Emulator integration and device backend acceptance remain pending. The Functions package lockfile is not yet committed to the remote branch.
- No Storage Rules, Functions or Firestore Rules were deployed. No Firebase data, project settings or billing plan were changed.
- Both Cloud Storage for Firebase and Cloud Functions require the Firebase Blaze plan (Storage requirement effective 2026-02-03). Do not link a billing account, upgrade the project or deploy any Firebase component without separate explicit Project Owner approval.
- The active source-of-truth handoff is `docs/T33_T34_PHASE_1_HANDOFF.md`. It records exact implementation, acceptance criteria, current test gaps and T34 boundary.
- Do not confuse this T33 delivery phase with the project-wide **PHASE 1 — SELECTIVE INTEGRATION FROM BRANCH HUY** later in this roadmap; they are separate planning tracks.

---

## 1. Quy tắc làm việc bắt buộc

### 1.1. Git và tích hợp source

**Quy tắc tích hợp đã được Project Owner chốt: `feature/tv1-phase-1` là branch tích hợp duy nhất cho toàn bộ quá trình hoàn thiện dự án.**

1. Mọi thay đổi hoàn thành phải được tích hợp trở lại `feature/tv1-phase-1`. Có thể tạo task branch/worktree khi cần cô lập công việc, nhưng task branch phải được tạo từ `feature/tv1-phase-1` và chỉ merge ngược về branch tích hợp này.
2. Không commit, push hoặc merge tính năng lên `main` trong giai đoạn phát triển. Giữ `main` nguyên trạng cho tới khi toàn bộ phạm vi dự án, kiểm thử hồi quy, rà soát bảo mật và tài liệu phát hành hoàn tất; chỉ thực hiện lần promotion/merge cuối từ `feature/tv1-phase-1` sang `main` khi Project Owner phê duyệt rõ ràng.
3. Không force-push; không xóa hoặc ghi đè branch thành viên.
4. **Không merge nguyên branch `huy` hoặc `duc` vào branch tích hợp.** Hai nhánh là nguồn tham chiếu; port theo nhóm file/tính năng sau khi kiểm tra dependency, kiến trúc, schema và hành vi.
4. Trước mỗi đợt port: ghi nhận SHA nguồn và SHA đích; so sánh diff; xác định file trùng tên, model trùng trách nhiệm, dependency, resource ID, Manifest, Firestore path và Rules.
5. Không lấy file cấu hình Firebase, `google-services.json`, API key, token, service-account hoặc secrets từ nhánh khác một cách mù quáng. Xác minh project ID và môi trường trước khi sử dụng.
6. Không xóa code cũ chỉ vì có implementation mới. Giữ implementation hiện tại cho tới khi thay thế đã build/test và được nghiệm thu.
7. Mỗi task có phạm vi file rõ ràng, commit riêng hoặc nhóm commit nhỏ có thể review, cập nhật tiến độ sau khi có bằng chứng.

### 1.2. Thiết kế và giao diện

- Giữ nguyên Design System đã được Project Owner duyệt; không tự đổi palette, typography, radius, spacing, theme hoặc quy tắc component.
- Android Native XML + Java 17; Light Mode only. Không chuyển sang Compose.
- Thiết kế Stitch là chuẩn tham chiếu màn hình; dữ liệu Stitch chỉ là mock/placeholder. Dữ liệu hiển thị thực tế phải đến từ Repository/API/Database.
- Duy trì screen ID, registry và shared-resource registry hiện có; không tạo ID màn hình trùng hoặc component dùng chung trùng chức năng.
- Được phép chỉnh XML và Java binding tương ứng trong giai đoạn tích hợp toàn dự án; mọi ID thay đổi phải được đồng bộ với ViewBinding/findViewById, Adapter, navigation và test.
- Không coi layout XML tồn tại là màn hình đã hoàn thành. Cần Activity/Fragment, Manifest, event, navigation, data, loading/error/empty state và kiểm thử.

### 1.3. Bảo mật và nghiệp vụ ngân hàng

- Default: Android client không được tự quyết định hoặc ghi trực tiếp số dư, ledger, trạng thái thanh toán, OTP verifier state, kết quả duyệt KYC, audit log hoặc quyền/role. **Ngoại lệ demo có giới hạn do Owner phê duyệt:** T25 (và T26 nếu được triển khai theo cùng phạm vi demo) có thể dùng Firestore client transaction + Rules kiểm tra cặp ghi nguyên tử trên dữ liệu giả lập mà thôi; OTP tạo trong app không phải trusted 2FA. Ngoại lệ này không được mở rộng sang dữ liệu thật hoặc production.
- Không giả lập giao dịch thành công bằng cách cập nhật số dư cục bộ/Firestore client.
- Giao dịch phải được xác minh số dư, hạn mức, chống xử lý lặp, ghi ledger nguyên tử và xác thực OTP phía trusted backend.
- Giao dịch giá trị cao cần quy trình xác minh danh tính/khuôn mặt có độ tin cậy phù hợp; ML Kit face detection trên thiết bị chỉ phát hiện khuôn mặt, không tự chứng minh danh tính.
- Nếu backend/API chưa tồn tại hoặc chưa có hợp đồng được duyệt, đánh dấu BLOCKED — BACKEND CONTRACT REQUIRED; hoàn thiện UI/state/client contract an toàn nhưng không tuyên bố tính năng bảo mật đã chạy thật.
- Không deploy Firebase Rules, seed dữ liệu live, thay project Firebase hoặc ghi dữ liệu thật nếu chưa có xác nhận riêng.

### 1.4. Quy trình nghiệm thu task

Mỗi task đi theo: **Inspect → Plan → Implement → Build → Test → Visual/Flow QA → Review → Document → Commit → Owner acceptance**.

Một task chỉ được báo COMPLETE khi:
- Phạm vi thay đổi đúng yêu cầu.
- Build/test đã chạy hoặc giới hạn môi trường được ghi rõ.
- Có bằng chứng kết quả thực tế; phân biệt test đã chạy với test đề xuất.
- Không còn lỗi blocker trong phạm vi task.
- Cập nhật tài liệu và commit SHA.
- Project Owner được thông báo để cập nhật bảng kế hoạch.

**Quy tắc giao tiếp của Coordinator:** Sau mỗi task hoàn thành, dừng lại, báo mã task, kết quả, file/commit, test và việc còn tồn đọng; chờ Project Owner đánh dấu bảng kế hoạch/ra lệnh task tiếp theo. Không tự chuyển sang task khác.

---

## 2. Snapshot branch tại lúc lập kế hoạch

Branch list được đọc từ GitHub ở thời điểm tạo tài liệu:

| Branch | HEAD SHA | Vai trò / ghi chú |
|---|---|---|
| `feature/tv1-phase-1` | `1e225ec2a87171f6370681e8a897d5327f13692a` | Branch tích hợp đang làm việc |
| `huy` | `520aabe2147879b1afc852203f32d29df2982e49` | Nguồn feature Customer/Officer, KYC, rates, services, chat, transaction history |
| `duc` | `b2616a6137561ef09cf94041c0429e8e3c63edf8` | Nguồn prototype transfer/deposit-withdraw/receipt/branches/utilities |
| `layout` | `19df98351c408b951926e865e98c551e180c948f` | Branch UI cũ; lịch sử/tiến độ khác branch hiện tại |
| `tai` | `dc14e0280f1bc7dd882920e4a2be03baa4237772` | Branch thành viên; không port nếu chưa có task cụ thể |
| `main` | `3e66515ff971ea9509ff20160b08702a0d29192a` | Release/default branch; không sửa trực tiếp |
| `feature/firebase-phase-2` | `21dd1e6ad23304ade6ea476e5e5c2af11ea5bb5b` | Firebase setup/handoff; kiểm tra trước khi tái sử dụng |

### 2.1. Kết quả so sánh sơ bộ

- `huy` và `feature/tv1-phase-1` đã diverged; compare tại thời điểm lập kế hoạch ghi nhận 4 commit riêng phía branch tích hợp và 243 commit phía `huy`, với khoảng 107 file khác biệt trong compare response. Các nhóm file nổi bật: Customer/Officer activities, repositories, models, ViewModels, chatbot, KYC, rates, services, transaction history, layouts, tests, Firebase rules/config.
- `duc` và branch tích hợp đã diverged; compare ghi nhận 1 commit riêng phía branch tích hợp và 247 commit phía `duc`, khoảng 39 file khác biệt. Các nhóm nổi bật: transfer, deposit/withdraw, receipt, nearby branches, utilities, customer repository/model, main dashboard, Gradle/Manifest/resources.
- `layout` và `tai` không được xem là nguồn merge tự động. Cần đọc lịch sử và diff theo task trước khi lấy file.
- Đây là snapshot tại thời điểm tạo roadmap; trước mỗi task phải fetch branch heads mới nhất và so sánh lại.
- Compare branch chỉ cho biết file khác nhau, **không chứng minh code chạy tốt hoặc phù hợp nghiệp vụ**.

---

## 3. Các giai đoạn hoàn thiện dự án

### PHASE 0 — PROJECT BASELINE & INVENTORY

**Mục tiêu:** Xác lập một baseline đáng tin cậy trước khi tích hợp.

| Task | Nội dung | Deliverable | Trạng thái |
|---|---|---|---|
| P0-01 | Fetch toàn bộ branch heads, xác nhận working branch và working tree | Branch/SHA snapshot | PARTIALLY DONE — snapshot GitHub đã lấy; cần kiểm tra local |
| P0-02 | Inventory Java, XML, drawable, values, Manifest, Gradle, Firebase Rules | Source inventory + dependency map | PLANNED |
| P0-03 | Map 56+ màn hình/screen IDs với XML, Activity, navigation, data source, test | Screen implementation matrix | PLANNED |
| P0-04 | So sánh `huy` / `duc` theo từng feature và xung đột model/schema | Selective port matrix | PARTIALLY DONE — sơ bộ |
| P0-05 | Chạy baseline build và test hiện tại, ghi lỗi trước tích hợp | Baseline validation report | PLANNED |
| P0-06 | Chốt source-of-truth cho Design System, screen registry, data schema và branch | Baseline decision log | PLANNED |

**Exit criteria:** Biết rõ code nào đang có, code nào thiếu, file nào trùng/xung đột, build baseline có trạng thái gì. Không bắt đầu merge hàng loạt trước khi hoàn thành.

### PHASE 1 — SELECTIVE INTEGRATION FROM BRANCH HUY

**Mục tiêu:** Tận dụng phần code Huy đã làm mà không phá kiến trúc/Design System hiện tại.

| Task | Nội dung |
|---|---|
| P1-01 | Audit từng feature trên `huy`: Customer management, Officer management, eKYC, interest rates, service catalog/orders, chatbot, transaction history, audit |
| P1-02 | So sánh model `UserProfile`, `Account`, `Transaction`, KYC và các model hiện tại; chọn canonical model |
| P1-03 | So sánh repositories và Firestore collection/path/field; lập mapping, không tự đổi schema |
| P1-04 | Port customer/profile/list/detail feature theo từng lát nhỏ |
| P1-05 | Port Officer customer management và KYC workflow |
| P1-06 | Port interest rate management và rate display |
| P1-07 | Port service catalog/order và transaction history nếu chưa có bản tương đương tốt hơn |
| P1-08 | Port chatbot, intent matching và deep-link router; rà soát API key/Gemini privacy/cost |
| P1-09 | Port audit feature chỉ khi có trusted write path và Rules phù hợp |
| P1-10 | Resolve Manifest, Gradle, resources, adapters, tests; build/test sau từng nhóm |

**Exit criteria:** Feature được port có navigation, repository/data mapping, UI state và test cơ bản; không có duplicate model/repository gây lỗi; không mở quyền Firestore trái chính sách.

### PHASE 2 — SELECTIVE INTEGRATION FROM BRANCH DUC

**Mục tiêu:** Tái sử dụng các màn hình/luồng Duc đã xây dựng và chuyển thành luồng ứng dụng thống nhất.

| Task | Nội dung |
|---|---|
| P2-01 | Audit transfer, deposit, withdraw, receipt, nearby branches, utilities từ `duc` |
| P2-02 | So sánh `Account`, `Transaction`, `Branch`, `CustomerRepository` với canonical model/repository |
| P2-03 | Port UI và form chuyển khoản nội bộ/liên ngân hàng; không bật financial write giả |
| P2-04 | Port deposit/withdraw và receipt theo luồng nghiệp vụ được duyệt |
| P2-05 | Port branch list/map/detail và xác định nguồn Maps/GPS/route |
| P2-06 | Port utilities hub và từng mini-flow; xác định tích hợp thật hay demo |
| P2-07 | Đồng bộ MainActivity/Customer navigation/Manifest/IDs với branch tích hợp |
| P2-08 | Build/test/visual QA và loại bỏ code trùng chỉ sau khi thay thế được xác nhận |

**Exit criteria:** Các màn hình được tái sử dụng đã dùng chung navigation, theme, model và repository; mọi giao dịch thật vẫn bị chặn an toàn nếu backend chưa sẵn sàng.

### PHASE 3 — CANONICAL ARCHITECTURE & DATA CONTRACT

**Mục tiêu:** Thống nhất nền tảng kỹ thuật sau khi đã nhận diện code của hai nhánh.

| Task | Nội dung |
|---|---|
| P3-01 | Chốt package structure và ownership giữa Activity, ViewModel, Repository, model/DTO |
| P3-02 | Chốt canonical Firestore schema root-level theo ERD/Rules đã duyệt |
| P3-03 | Viết mapping document ↔ model; chuẩn hóa field names, nullability, timestamps, money types |
| P3-04 | Chuẩn hóa repository callback/state/error; phân biệt offline, permission denied, not found, invalid data |
| P3-05 | Chuẩn hóa loading/empty/error/retry/offline state dùng chung |
| P3-06 | Rà soát Firestore Rules, Storage Rules, indexes, emulator tests và môi trường Firebase |
| P3-07 | Chuẩn hóa logging, input validation, lifecycle, listener cleanup và duplicate request handling |
| P3-08 | Cập nhật ERD/API/data contract docs |

**Exit criteria:** Một nguồn sự thật cho model/schema, không truy cập chéo database ngoài repository, không còn đọc nhầm nested/root collection, mọi error được phân loại.

### PHASE 4 — DESIGN SYSTEM & SCREEN-BY-SCREEN UI ALIGNMENT

**Mục tiêu:** Chỉnh toàn bộ giao diện theo Stitch và Design System đã duyệt, không thiết kế lại tùy tiện.

| Task | Nội dung |
|---|---|
| P4-01 | Audit toàn bộ 56+ screen IDs: Stitch reference ↔ XML ↔ Java ↔ navigation |
| P4-02 | Rà soát theme, colors, typography, dimens, shapes, status/navigation bars |
| P4-03 | Chuẩn hóa shared components: app bars, buttons, fields, cards, bottom nav, dialogs, badges |
| P4-04 | Nhóm màn Auth/Onboarding/Login/OTP/Reset/Lockout |
| P4-05 | Nhóm Customer Home/Accounts/Checking/Saving/Mortgage |
| P4-06 | Nhóm Transfer/Deposit/Withdraw/Confirmation/OTP/Face/Result/Receipt |
| P4-07 | Nhóm Transaction History/Detail/Notifications/Profile/Security |
| P4-08 | Nhóm Utilities và các mini-flow |
| P4-09 | Nhóm Map/Branch/Walking Navigation |
| P4-10 | Nhóm Chatbot |
| P4-11 | Nhóm Officer Dashboard/Customer Management/eKYC/Interest Rates |
| P4-12 | Cập nhật screen registry, resource registry, ID binding map sau mỗi batch |

**Exit criteria:** Màn hình khớp Stitch đã duyệt, responsive, không tràn/cắt/chồng, dùng shared resources đúng chuẩn; Java bindings và navigation không bị gãy. Mỗi batch 5–8 màn hình, review và nghiệm thu riêng.

### PHASE 5 — CUSTOMER END-TO-END JOURNEYS

**Mục tiêu:** Hoàn thiện các luồng khách hàng theo thứ tự phụ thuộc.

| Task | Luồng |
|---|---|
| P5-01 | Splash → Onboarding → Login → Role routing → Customer Home |
| P5-02 | Forgot password → OTP → Reset password → Login |
| P5-03 | First-login password change nếu schema/backend hỗ trợ |
| P5-04 | Customer Home → Account list → Checking/Saving/Mortgage detail |
| P5-05 | Account detail → Transaction history → Transaction detail/receipt |
| P5-06 | Customer profile → Edit profile → Security settings → Logout |
| P5-07 | eKYC registration/status/retry |
| P5-08 | Notification list/detail/read state |
| P5-09 | Session timeout, offline recovery, app process recreation, deep links |

### PHASE 6 — OFFICER END-TO-END JOURNEYS

**Mục tiêu:** Hoàn thiện nghiệp vụ nhân viên ngân hàng.

| Task | Luồng |
|---|---|
| P6-01 | Officer Login → Officer Dashboard → Role guard |
| P6-02 | Customer list/search/filter/detail |
| P6-03 | Create customer → identity/KYC capture → validation |
| P6-04 | Create/link bank account → result/credential handoff theo chính sách an toàn |
| P6-05 | Edit customer profile và kiểm soát quyền |
| P6-06 | Customer accounts/transactions read-only hoặc quyền được duyệt |
| P6-07 | KYC review/approve/reject qua trusted backend |
| P6-08 | Interest rate list/edit với Officer authorization |
| P6-09 | Officer profile/change password/logout/audit trail |

### PHASE 7 — TRANSACTION, OTP & TRUSTED SECURITY

**Mục tiêu:** Chỉ đưa giao dịch tài chính vào hoạt động thật khi có backend đáng tin cậy.

| Task | Nội dung |
|---|---|
| P7-01 | Xác nhận backend owner, môi trường, API contract, authentication và deployment |
| P7-02 | Định nghĩa transaction state machine và idempotency contract |
| P7-03 | Implement server-side balance/limit validation và atomic ledger writes |
| P7-04 | OTP challenge/verify/expiry/rate limit/resend/replay protection server-side |
| P7-05 | Face verification cho giao dịch giá trị cao bằng giải pháp identity verification được duyệt |
| P7-06 | Internal transfer end-to-end |
| P7-07 | Interbank transfer và provider integration |
| P7-08 | Deposit/withdraw/payment gateway (VNPay/Stripe) theo credentials sandbox/live được duyệt |
| P7-09 | Shared confirmation/result/receipt và transaction history consistency |
| P7-10 | Security tests: unauthorized access, duplicate requests, race conditions, replay, timeout, tampering |

**BLOCKING RULE:** Nếu chưa có backend contract hoặc trusted service, các task tương ứng phải ở trạng thái BLOCKED; chỉ hoàn thiện UI, validation phía client và error state. Không được tự tạo giải pháp client-only rồi gọi là bảo mật hoàn chỉnh.

### PHASE 8 — UTILITIES, MAPS & CHATBOT INTEGRATIONS

| Task | Nội dung |
|---|---|
| P8-01 | Electricity bill lookup/payment contract |
| P8-02 | Water bill lookup/payment contract |
| P8-03 | Mobile top-up provider contract |
| P8-04 | Flight search/booking flow and provider |
| P8-05 | Movie ticket flow and provider |
| P8-06 | Hotel booking flow and provider |
| P8-07 | E-commerce catalog/cart/checkout contract |
| P8-08 | Maps SDK/API key restrictions, location permission and branch data |
| P8-09 | Nearest branch and shortest walking route implementation |
| P8-10 | Chatbot response quality, privacy, API key protection, cost limits and deep-link tests |

Mỗi tiện ích phải ghi rõ: real provider integration, sandbox, mock/demo, hoặc unavailable. Không mô tả mock flow là tích hợp thật.

### PHASE 9 — QUALITY, TESTING & HARDENING

| Task | Nội dung |
|---|---|
| P9-01 | Unit tests cho validators, calculators, mappers, state machines, lockout |
| P9-02 | Repository tests với Firebase Emulator hoặc test doubles |
| P9-03 | Firestore/Storage Rules tests và chạy bằng JDK phù hợp |
| P9-04 | UI/instrumentation tests cho auth, role, navigation và critical journeys |
| P9-05 | Regression matrix cho Customer và Officer |
| P9-06 | Accessibility, touch target, font scaling, keyboard, screen sizes |
| P9-07 | Offline/slow network/permission denied/empty/error/retry testing |
| P9-08 | Security/privacy review, dependency audit và secrets scan |
| P9-09 | Performance, memory, lifecycle, crash and log review |
| P9-10 | Full clean build, test report and defect closure |

**Không ghi PASS** nếu test chưa chạy. Ghi rõ NOT RUN / BLOCKED / FAILED / PASSED và môi trường chạy.

### PHASE 10 — RELEASE, DEMO & PROJECT DOCUMENTATION

| Task | Nội dung |
|---|---|
| P10-01 | Chốt feature matrix: implemented / demo-only / blocked / not in scope |
| P10-02 | Chuẩn bị Firebase/backend demo environment và seed data giả lập |
| P10-03 | Rà soát manifest permissions, app label/icon, version, signing và build variants |
| P10-04 | Tạo release APK/AAB theo cấu hình được duyệt |
| P10-05 | Viết test evidence, known limitations, setup/run guide |
| P10-06 | Cập nhật kiến trúc, ERD, screen map, API/data contract |
| P10-07 | Chuẩn bị báo cáo môn học, slide/demo script và phân công đóng góp |
| P10-08 | Owner acceptance, tag/release và kế hoạch bảo trì |

---

## 4. Task status convention

Dùng thống nhất các trạng thái:

- `NOT STARTED`: chưa bắt đầu.
- `IN PROGRESS`: đang thực hiện.
- `REVIEW REQUIRED`: đã có implementation, đang review.
- `BLOCKED`: bị chặn bởi dependency hoặc quyết định chưa có.
- `ACCEPTED / COMPLETE FOR CURRENT SCOPE`: Project Owner chấp nhận trong phạm vi hiện tại; có thể còn hardening/deferred validation.
- `COMPLETE`: đạt exit criteria và đã được nghiệm thu.
- `DEFERRED`: Project Owner chủ động hoãn.
- `NOT APPLICABLE`: xác nhận không áp dụng.

Không tự chuyển task từ BLOCKED/DEFERRED sang COMPLETE nếu không có bằng chứng hoặc quyết định của Project Owner.

---

## 5. Existing work carried forward (không được làm lại nếu không có lý do)

Các mục dưới đây là trạng thái từ tiến độ/hội thoại trước; agent phải xác minh trong source và giữ lịch sử:

| Task / Area | Trạng thái mang sang | Lưu ý |
|---|---|---|
| T10 Authentication/Role/Navigation | ACCEPTED / COMPLETE FOR CURRENT SCOPE | Không đồng nghĩa đã hoàn thành mọi hardening bảo mật |
| T25 Login lockout UX | Owner reported 5 emulator scenarios passed | Local UX lockout; không thay thế server-side brute-force protection |
| T29 CameraX + ML Kit face detection | Owner accepted recognition stability | Face detection không phải trusted identity verification |
| T48 Firestore Rules test setup | ACCEPTED / COMPLETE FOR CURRENT SCOPE | 12 test cases đã tạo; chưa chạy thành công do Firebase CLI yêu cầu JDK 21+; tuyệt đối không ghi là 12 tests passed |
| T49 Loading/offline/network error handling | NEXT TASK / NOT STARTED | Đã phát hiện nguy cơ transient Firestore failure bị xử lý như sign-out; cần xử lý an toàn, fail-closed khi chưa xác minh role |
| T17 Mortgage schedule enhancement | DEFERRED | Chủ dự án đã yêu cầu bỏ qua phần 120 kỳ/2 tuần; không tự khởi động lại |
| T23/T24 trusted OTP + transaction backend | BLOCKED pending trusted backend contract | Không được gọi OTP client-side là trusted; T25 có ngoại lệ demo-only được Owner duyệt |
| T30 High-value face verification | BLOCKED pending trusted verification backend | Không gọi ML Kit face detection là identity verification |
| T25 Customer demo deposit / withdraw | CORE HAPPY PATH OWNER-VERIFIED (2026-11-30) | Firestore Rules deployed to ebank-final; Owner confirmed deposit confirmation succeeds. Remaining negative/edge tests not fully evidenced. Client OTP is demo-only. |
| T26 Internal demo transfer | IMPLEMENTATION SOURCE ADDED — VALIDATION PENDING | Form, confirmation, local demo OTP, atomic paired account/ledger repository and narrow Rules source added. Gradle / Rules Emulator / device tests not run; Rules not deployed. |

Các trạng thái này là context handoff, không thay thế bằng chứng build/test mới.

---

## 6. Quy tắc cập nhật tài liệu sau mỗi task

Khi hoàn thành một task, agent phải cập nhật:
1. Task ID, tên và trạng thái.
2. Những file đã đọc/sửa/thêm/xóa.
3. Quyết định kỹ thuật và lý do.
4. Những phần được port từ branch nào, source SHA nào.
5. Build/test command đã chạy và kết quả thực tế.
6. Visual/device checks đã thực hiện; nếu không có emulator thì ghi rõ.
7. Known issues, deferred items và dependency.
8. Commit SHA + branch.
9. Task tiếp theo được đề xuất, nhưng **không tự triển khai task kế tiếp**.

Cập nhật `docs/TV1_PROGRESS.md` cho work log kỹ thuật chi tiết. Cập nhật roadmap này khi task status/phase thay đổi. Không xóa lịch sử.

---

## 7. IDE Agent task handoff template

Mỗi lần giao việc cho IDE Agent, tạo handoff với cấu trúc:

```text
PROJECT: TDT Bank Mobile Banking — Sovereign Elite
REPOSITORY: nguyenvantai-imfine/final_mobile
BASE BRANCH: feature/tv1-phase-1
TASK ID:
TASK NAME:
OBJECTIVE:
SOURCE BRANCH / SOURCE SHA (if porting):
FILES TO INSPECT:
FILES ALLOWED TO MODIFY:
FILES OUT OF SCOPE:
APPROVED DESIGN REFERENCES:
EXPECTED USER FLOW:
DATA / API CONTRACT:
SECURITY CONSTRAINTS:
IMPLEMENTATION STEPS:
ACCEPTANCE CRITERIA:
BUILD / TEST COMMANDS:
REQUIRED EVIDENCE:
DOCUMENTATION TO UPDATE:
STOP CONDITION:
Do not start another task without Project Owner authorization.
```

---

## 8. First execution sequence

Sau khi Project Owner chấp thuận roadmap, thứ tự bắt đầu:

1. **P0-02 + P0-03:** Hoàn thiện inventory và screen implementation matrix.
2. **P0-04:** Lập selective port matrix cho `huy` và `duc`, xác định overlap/conflicts.
3. **P0-05:** Xác nhận baseline build/test.
4. Chọn một feature nhỏ, ít phụ thuộc để thử quy trình port end-to-end; chỉ mở rộng sau khi review thành công.
5. Chuyển sang PHASE 1, rồi PHASE 2; không merge nguyên branch.
6. Tiếp tục architecture/data alignment và UI/flow integration theo dependency.

**Current next action:** Project Owner review/approve roadmap. Sau khi được duyệt, Coordinator chỉ bắt đầu task P0-02/P0-03 theo chỉ đạo và báo hoàn thành từng task để Owner cập nhật bảng kế hoạch.


---

## 9. Project Owner decisions — T01 to T07 scope and authoritative data model

**Updated:** 2026-11-30  
**Authority:** Explicit Project Owner instructions in the project conversation.

### 9.1 Task scope decisions

| Task | Owner decision | Coordinator handling |
|---|---|---|
| T01–T04 | COMPLETE | Treat as complete; do not reopen report-related deliverables. |
| T05 | Flow design completed | Use the designed flows as approved functional input. Verify implementation during the relevant coding tasks. |
| T06 | SKIPPED | Owner will distribute/install the app using an APK link. Do not build a QR distribution workflow unless explicitly requested later. |
| T07 | ERD / Firestore schema definition | Use docs/ERD_TDT_BANK_COMPLETE.md as the authoritative schema reference. T07 is complete as a design/documentation deliverable; source migration remains separate follow-up work. |
| T08 onward | Code/logic work only | Focus on implementation, data access, security, integration and tests. Ignore report-writing tasks in T01–T68. |

The Owner's task-by-task workflow remains mandatory: complete one task, report its ID and evidence, stop, and wait for the Owner to update the plan and authorize the next task.

### 9.2 Authoritative Firestore schema

- **Required reference:** docs/ERD_TDT_BANK_COMPLETE.md.
- It contains the Owner-supplied complete Mermaid ERD, the 16-collection inventory, document paths, field contracts, enum values, relationship semantics, security boundaries and source-alignment findings.
- Treat this ERD as authoritative for every subsequent IDE Agent and coding task.
- Do not invent or add a separate bills collection. Bill-payment information is stored in orders with type=BILL and the bill-specific fields defined by the ERD.
- Keep accounts and transactions at root-level collection paths. The users/{uid}/chat_messages/{messageId} subcollection is the chat path defined by the ERD.
- Passwords remain in Firebase Authentication; LOGIN_LOOKUP stores aliases and canonical UID/email only.
- Persist VND values as integer amounts; TRANSACTIONS uses positive amount + credit direction; rates use annualRateBps.
- OTP verifier documents are trusted-backend-only. No client reads/writes to OTP secrets.

### 9.3 Known implementation alignment work — do not silently redefine the ERD

Source inspection on 2026-11-30 found root-level collection reads in AccountRepository and BankDataRepository, but also found legacy/UI contract mismatches:

1. FirestoreTestDataSeeder.java writes nested users/{uid}/accounts and nested account transactions, and its banks document shape differs from the Owner ERD. It must not be used as a canonical seeder until a dedicated code task replaces or isolates it.
2. UserProfile.java has legacy fields and does not yet represent the full USERS contract.
3. BankAccount.java is a UI model with fields such as userId/accountType/accountNumber and double-valued balance; map it to canonical ownerUid/type/number and integer VND fields at repository boundaries.
4. AccountTransaction.java is a presentation model with signed double amount; the canonical ledger uses positive integer amount and credit, together with balanceBefore/balanceAfter.
5. MortgageInstallment.java contains presentation-only/legacy fields and a DUE status; canonical LOAN_INSTALLMENTS uses installmentNumber and UPCOMING/PAID/OVERDUE.
6. firebase-seed/seed.js contains the demo-only isDemo extension used by the current pre-auth lookup security condition. Keep this clearly documented as an implementation extension, not a canonical business field.
7. Rules/index/query and seed compatibility still require source-level audit and Emulator validation; the prior Rules test attempt did not execute because of the local JDK prerequisite.

Do not combine all these migrations into T07. Assign each code change to its proper later task, preserve compatibility through explicit adapters, and add tests. No live Firebase deployment or mutation is authorized by this section.

### 9.4 Next-task stop condition

T07 has been documented and the Owner-supplied ERD is recorded. The Coordinator must now stop and wait for the Owner to mark T07 and authorize T08. Do not start T08 or another task automatically.


---

## 10. Project Owner update — T08 design and T09/T10 source audit

**Updated:** 2026-11-30  
**Authority:** Project Owner instruction and source inspection of feature/tv1-phase-1.  
**This section supersedes the older “next task = T08” stop instruction in Section 9.4.**

### 10.1 Latest scope decisions

| Task | Current decision |
|---|---|
| T08 | DESIGN COMPLETE — Owner confirms the Customer/Officer flows and Figma screens have already been created. Do not redo design. |
| T09 | Core implementation is present; REVIEW REQUIRED for explicit current-source login/logout runtime confirmation on both roles. |
| T10 | ACCEPTED / COMPLETE FOR CURRENT TV1 SCOPE by explicit Owner decision on 2026-11-29. Preserve deferred hardening notes below. |
| T11 onward | Not authorized by this instruction. Wait for Owner to update the plan and explicitly authorize the next task. |

### 10.2 T09 — Firebase Auth Login / Logout

Source paths inspected:
- app/src/main/java/com/example/ck_mobile/ui/auth/LoginActivity.java
- app/src/main/java/com/example/ck_mobile/ui/auth/LogoutConfirmDialogFragment.java
- app/src/main/java/com/example/ck_mobile/utils/AuthSessionHelper.java
- app/src/main/java/com/example/ck_mobile/utils/SessionManager.java
- app/src/main/AndroidManifest.xml
- app/src/main/java/com/example/ck_mobile/MainActivity.java

Verified in source:
- Login accepts email, normalized phone or normalized account number.
- Phone/account identifiers resolve through login_lookup; canonical email is authenticated using FirebaseAuth.
- After sign-in, the app reads users/{uid}, validates a recognized role and routes Customer/Officer to their corresponding main Activity.
- Shared logout confirmation is connected from Customer Profile and Officer flows.
- Logout clears the local session, stops SessionWatchService, signs out Firebase Auth and clears the task stack back to Login.
- Ten-minute inactivity timeout and the task-removed-from-recents sign-out path exist.
- Local five-attempt / 30-second lockout state is persisted in app-private SharedPreferences; this is UX behavior, not server-side brute-force protection.

T09 acceptance note:
- The core implementation meets the task's described code shape.
- The progress record does not contain a distinct runtime evidence entry explicitly covering both CUSTOMER and OFFICER login plus confirmed/cancelled logout on the latest integrated source.
- Therefore keep T09 at **CORE IMPLEMENTATION PRESENT — REVIEW REQUIRED** until the Owner confirms those runtime checks. Do not invent test evidence.
- Forgot-password, biometric and other auxiliary Login controls still have development placeholders; they are not required by the narrow T09 task description, but remain future feature work if the Owner wants them.

### 10.3 T10 — Customer/Officer role navigation and Firestore Rules

Source paths inspected:
- app/src/main/java/com/example/ck_mobile/ui/base/BaseSecureActivity.java
- app/src/main/java/com/example/ck_mobile/utils/RoleAccessPolicy.java
- app/src/main/java/com/example/ck_mobile/ui/customer/
- app/src/main/java/com/example/ck_mobile/ui/officer/
- app/src/main/AndroidManifest.xml
- firestore.rules
- app/src/test/java/com/example/ck_mobile/utils/RoleAccessPolicyTest.java
- firestore-tests/firestore.rules.test.js

Verified in source:
- Role routing allows only CUSTOMER or OFFICER and clears the old Activity task stack.
- Customer and Officer main Activities and their protected child Activities use BaseSecureActivity and declare a required role.
- BaseSecureActivity re-reads users/{uid} on Activity start and rejects unauthenticated access, locked profiles and mismatched roles.
- Internal Login/Customer/Officer Activities are marked exported=false in the Manifest; MainActivity is the launcher.
- Firestore Rules derive active access from profile status ACTIVE and Officer access from active status + role OFFICER. Customer data reads are ownership-scoped; privileged writes and OTP access are denied to Android clients.
- RoleAccessPolicyTest includes four unit-test methods for case/whitespace normalization, matching role, cross-role denial and null/blank denial.
- A dedicated 12-case Firestore Rules Emulator suite exists.

Owner acceptance and test boundary:
- The Owner explicitly accepted T10 as **COMPLETE FOR CURRENT TV1 ACCEPTANCE SCOPE** on 2026-11-29, covering role navigation, role guard, session/logout and local lockout UX.
- The Owner-reported Gradle build/test success and five local lockout Emulator scenarios are recorded in docs/TV1_PROGRESS.md.
- The 12 Firestore Rules Emulator tests have **not executed**: the recorded run stopped before Emulator startup because Firebase CLI 15.37.0 required JDK 21+. Do not describe these Rules tests as passed.
- First-login mandatory password change and server-side login abuse throttling remain deferred security hardening, per Owner acceptance.

### 10.4 Follow-up findings — record, do not silently change scope

1. LoginActivity.fetchUserProfileAndRoute, MainActivity.routeStartupSession and BaseSecureActivity.verifyUserAccess reject LOCKED but do not explicitly require status == ACTIVE. The Firestore Rules do require ACTIVE for protected data. Recommended follow-up: use one consistent fail-closed profile-state policy across login, startup and protected Activity gates.
2. Firestore profile-read failures after Auth sign-in/startup/protected Activity currently sign out or redirect. This is fail-closed but can convert a transient network issue into a forced logout. Keep retry/session recovery aligned with the existing T49 loading/offline task rather than claiming that offline recovery is done.
3. login_lookup allows a narrow unauthenticated direct-get path only for fabricated demo data and the demo email domain. Never store real phone/account identifiers in that collection.
4. Firestore Rules test execution remains a T48 validation prerequisite; preserve the JDK 21+ blocker in all handoffs.

### 10.5 Stop condition

T08 design is accepted; T09/T10 source inspection is documented. The Coordinator must report the T09/T10 findings and wait for the Owner to update the task tracker. Do not begin T11 or another task without explicit Owner authorization.


### 10.6 Owner confirmation and T11/T12 continuation (2026-11-30)

- Owner confirmed T09 and T10 have both been manually tested. Record T09 as **OWNER TESTED / COMPLETE** and preserve T10 as **OWNER ACCEPTED / COMPLETE FOR CURRENT TV1 SCOPE**. This is owner-reported runtime evidence; do not imply the Coordinator reran the tests.
- T11 workbook definition: Customer Home (Fragment + XML + BottomNavigationView), account overview and menu; acceptance is Customer can see Home + menu.
- T11 source audit on `feature/tv1-phase-1` found the Customer Home feature is functionally implemented in `CustomerMainActivity.java` + `activity_home_customer.xml`: it loads profile/KYC, accounts and recent transactions, provides balance visibility, account/mortgage/history/profile navigation and customer tabs.
- Architecture mismatch: the Home is an Activity rather than a Fragment, and its bottom bar in `activity_home_customer.xml` is a custom LinearLayout with clickable tab children, not a Material BottomNavigationView. `CustomerNavigation` supports both styles, but the Home screen itself currently uses the custom LinearLayout.
- T11 status: **FUNCTIONAL IMPLEMENTATION PRESENT — ARCHITECTURE ACCEPTANCE REQUIRED**. No Java/XML changes, build or tests were run during this audit. Do not mark complete until Owner accepts the current custom navigation/Activity architecture or authorizes a refactor to Fragment + BottomNavigationView.
- T12 definition: Customer profile view/edit for full name, phone, address and password change; edits must persist to Firestore. T12 is not started and must wait until T11 is resolved.
- Continue to update `docs/TV1_PROGRESS.md` and this roadmap after each task. Keep all integration on `feature/tv1-phase-1`; do not merge to `main`.


### 10.7 T11 owner acceptance and T12 implementation gate (2026-11-30)

- Owner accepted the existing `CustomerMainActivity` + custom `LinearLayout` bottom navigation. T11 is **COMPLETE — OWNER ACCEPTED CURRENT IMPLEMENTATION**; do not refactor to Fragment/Material BottomNavigationView.
- T12 source audit inspected CustomerProfileActivity, BankDataRepository, profile/edit/password XML layouts, Manifest and Firestore Rules.
- Profile read/display is implemented. Edit-profile and change-password XML layouts exist, but corresponding Customer Activities and Manifest registrations are missing; no profile update repository method or wired entry points exist.
- Firestore Rules explicitly deny all client writes to `users/{uid}`. Do not weaken this rule to permit arbitrary self-updates.
- Phone is a login alias; a safe phone update must validate uniqueness and synchronize the normalized login lookup record with the user profile. No trusted Cloud Functions/backend implementation was found in the repository root.
- Password change can use Firebase Auth reauthentication followed by updatePassword; never store passwords in Firestore.
- T12 status: **NOT COMPLETE — BLOCKED ON TRUSTED PROFILE UPDATE CONTRACT**. Recommended contract: callable Cloud Function or authenticated backend endpoint that verifies caller UID, validates allowed fields and phone uniqueness, atomically updates users/{uid} + login lookup aliases, writes updatedAt/audit log, and refuses client-supplied role/status/kycStatus.
- No application source, Firestore Rules, build or tests were changed/run during this audit. Documentation only.
- Before implementing T12, Owner must approve the trusted profile update mechanism (Cloud Functions or an existing backend/API). Keep all integration on `feature/tv1-phase-1`.


### 10.8 T12 owner decision and trusted Cloud Functions implementation (2026-11-30)

- Owner selected **Firebase Cloud Functions** as the trusted backend for profile updates.
- T12 implementation has been committed on `feature/tv1-phase-1`; no merge to `main`.
- Backend: 2nd-gen callable `updateCustomerProfile`, region `asia-southeast1`, Node.js 22. It derives identity from Firebase Auth callable context, accepts only `fullName`, `phone`, `address`, requires ACTIVE CUSTOMER, checks canonical Auth email consistency, normalizes Vietnamese phone, enforces alias uniqueness and performs profile + `login_lookup` + audit changes in one Firestore transaction.
- Old phone alias is deleted only if it exists and belongs to the authenticated UID. Audit stores changed field names, not old/new personal values.
- Android integration adds Firebase Functions SDK, Customer Edit Profile Activity, Customer Change Password Activity, manifest entries and profile-screen navigation. Profile edit calls the trusted callable. Password change uses Firebase Auth reauthentication + `updatePassword`; passwords are never written to Firestore.
- `firestore.rules` remains unchanged and continues denying all client writes to `users/{uid}`.
- Runtime Node.js 22 is pinned in `functions/package.json` and `firebase.json`; do not switch to Node.js 20 (decommissioned).
- The existing demo-only unauthenticated `login_lookup` read rule is preserved. Real-customer pre-auth phone resolution remains a separate security task; do not broaden this rule.
- A temporary isolated check of the pure profile validator passed 5/5 checks. Full Functions build/test, Emulator transaction/Rules tests, Android Gradle build, device tests and live Firebase deployment have **NOT RUN**.
- **T12 status: IMPLEMENTATION COMMITTED — VALIDATION / DEPLOYMENT / OWNER DEVICE ACCEPTANCE PENDING.** Do not mark complete until these checks pass.
- Before live deployment, confirm `.firebaserc` target `ebank-final`, billing plan, enabled APIs and CLI/runtime prerequisites. No deployment was authorized or performed in this session.
- Detailed handoff and evidence are recorded in `docs/TV1_PROGRESS.md`, Session 36. Stop here; do not start T13 without Owner authorization.


### 10.9 T12 re-audit against TV2/TV3 source branches (2026-11-30)

Owner clarified that T12 is assigned to TV2 (`duc`), TV3 is `huy`, and all UI/layout/screen references remain on `feature/tv1-phase-1`.

**Branch review and selective reuse decision**
- Compared `duc` and `huy` against `feature/tv1-phase-1`. Both histories are divergent; no branch merge or cherry-pick was performed.
- TV2 `ActivityProfile` + `CustomerRepository` use a singleton sample profile and in-memory mutation followed by a success Toast. This is mock-only and does not persist to Firestore/Auth. Do not port it.
- TV3 `UserProfile` confirms the canonical user field names and is useful as a contract reference.
- TV3 `CustomerRepository.updateCustomer` is an Officer editing a Customer, not Customer self-service. It uses client-side writes that are denied by current Rules, lacks transactional phone uniqueness, omits canonical login_lookup fields, and its audit detail contains personal data. Do not port it.
- Therefore no source file from `duc` or `huy` is safe to import directly for T12. Their field names and flow intent were reviewed; T12 remains implemented with the trusted callable on the integration branch.

**Integration source of truth**
- UI and navigation: `feature/tv1-phase-1` only.
- Profile writes: Firebase callable `updateCustomerProfile`, not Android client Firestore writes.
- Password changes: Firebase Auth reauthentication + updatePassword; never Firestore.
- Current Firestore Rules remain unchanged and continue denying direct client writes to `users/{uid}`.

**Correction**
- Fixed the Change Password action label by adding `change_password_submit_button` and using it in both the XML layout and Activity retry state. Commits: `fbc467c5bea4eb369f2c42320c167e9c64e89cb4`, `1ae0e3544a8e32ef2f7088d53727654a5bc33023`, `6a42a849661668c51871635739615f6d8b0d79f4`.

**Status**
- T12: **IMPLEMENTATION COMMITTED — VALIDATION / DEPLOYMENT / OWNER DEVICE ACCEPTANCE PENDING**.
- This re-audit did not run Gradle, JUnit, Functions npm build/test, Firestore Emulator, device tests or deployment. The prior isolated 5/5 validator check is not full backend validation.
- Do not deploy to `ebank-final` without explicit Project Owner authorization. Do not start T13 before T12 acceptance.


### 10.10 T12 Owner decision — migrate profile edits to Firebase Spark-compatible direct Firestore (2026-11-30)

**This section is the latest T12 direction and supersedes the Cloud Functions profile-update implementation direction in Sections 10.8–10.9.** Sections 10.8–10.9 remain historical records of what was previously implemented and reviewed; do not treat their callable/deployment instructions as current.

- Owner confirmed `ebank-final` is on Firebase Spark and selected **Option A: Android Firestore SDK direct update guarded by restrictive Firestore Security Rules**. Do not upgrade billing or retry Cloud Functions deployment as the T12 solution.
- Current approved editable profile fields: **`fullName` and `address` only**, on the authenticated user's own `users/{uid}` document, and only while the profile is an ACTIVE CUSTOMER.
- Phone remains displayed but read-only. Defer phone editing until a safe atomic uniqueness and `login_lookup` update mechanism is designed and tested. Phone is a login alias; changing only `users/{uid}.phone` is not acceptable.
- Password change remains Firebase Authentication reauthentication + `updatePassword`; never persist passwords in Firestore.
- Preserve immutable/security-sensitive fields: email, phone, accountNumber, role, status, KYC data, account links and financial fields. Keep user create/delete and all client writes to `login_lookup`, `audit_logs`, accounts, transactions, orders, KYC and OTP denied.
- Do not let Android manufacture trusted audit records. The former callable's server-side audit capability is not automatically preserved by direct client writes; retain this as a documented limitation. Do not loosen audit-log Rules.
- Do not add `updatedAt` to the client-write allow-list without reviewing the canonical ERD, current document contract and timestamp validation first.
- Source review found the current Rules deny all root user updates; the Rules tests have no allowed self-profile update cases; `EditProfileActivity` still invokes the callable; and the phone input remains editable. No source changes have yet been made for the Spark migration.
- Previously reported tests/builds belong to the old callable implementation and are not evidence that the new direct-Firestore path works. The Owner reported actual profile edits did not persist. The Spark migration remains **NOT IMPLEMENTED / NOT VALIDATED**.
- Required sequence: add narrowly scoped Rules + Emulator allow/deny tests; migrate EditProfileActivity to Firestore SDK update for fullName/address only; make phone read-only; run Emulator tests, Gradle build/JUnit and Owner device acceptance.
- No Rules deployment, live Firestore mutation, Cloud Functions deployment, billing change, merge or main update is authorized.
- **T12 status: OWNER-APPROVED SPARK MIGRATION — IMPLEMENTATION NOT STARTED / NOT VALIDATED.** Original phone-edit acceptance remains deferred. Do not start T13 until T12 scope and acceptance are resolved.
- Detailed source paths, constraints, validation boundary and next actions are recorded in `docs/TV1_PROGRESS.md`, Session 38.


### 10.11 T12 Spark-compatible source migration (2026-11-30)

**This section records the implemented source changes after the Owner decision in Section 10.10. It does not mark T12 complete.**

- `firestore.rules` now permits an authenticated Customer to update their own `users/{uid}` document only when the stored target profile is ACTIVE/CUSTOMER and the non-empty affected-key set is limited to `fullName` and/or `address`. Changed values are type-checked and validated by trimmed character length; whitespace-only values are rejected. Create/delete remain denied.
- The Emulator suite now covers successful allowed edits, invalid values, protected-field injection, cross-user access, locked Customer, Officer and unauthenticated attempts, and denied create/delete.
- `EditProfileActivity` uses Firestore SDK `update()` for changed name/address only. The phone input is read-only with an explanatory helper. Password change remains Firebase Authentication reauthentication + `updatePassword`. The unused Firebase Functions Android SDK dependency was removed; the server-side `functions/` source is retained but not deployed.
- `firestore-tests/README.md` reflects the added cases. The former Cloud Functions callable source remains but is not used by this Activity and must not be deployed as the current Spark solution.
- Source changes are committed on `feature/tv1-phase-1`; commit SHAs and file paths are recorded in Session 39 of `docs/TV1_PROGRESS.md`.
- Validation has **NOT RUN**: Rules Emulator tests, Android assembleDebug, JUnit and device acceptance remain pending. The isolated execution environment could not clone GitHub because DNS resolution for `github.com` failed; this is not a test result.
- No live Rules deployment, live Firestore mutation, Cloud Functions deployment, billing change, merge or main update was performed.
- Phone editing remains deferred because phone is a login alias and requires a safe unique/atomic `login_lookup` migration. Direct client profile update does not create trusted audit logs or update `updatedAt`.
- **Current T12 status: SPARK-COMPATIBLE SOURCE MIGRATION IMPLEMENTED — EMULATOR / ANDROID VALIDATION PENDING.** Original phone-edit acceptance remains unresolved; do not mark T12 complete or start T13.
- Required next action: Owner/IDE runs `cd firestore-tests && npm test`, `./gradlew :app:assembleDebug`, and `./gradlew :app:testDebugUnitTest`; fix failures, then perform Android device checks and obtain Owner decision on the deferred phone-edit scope. Do not deploy Rules without explicit approval.


### 10.12 T12 Firestore Rules Emulator validation passed (2026-11-30)

- Owner ran `npm test` from `firestore-tests` after the nested Firebase config was corrected in Session 40.
- Result: **19 tests passed, 0 failed**, process exit code **0**. The isolated Firestore Emulator used project ID `demo-tdt-bank`.
- The `PERMISSION_DENIED` log lines correspond to expected negative authorization attempts; they did not cause test failures. The test runner completed successfully.
- This is local Emulator validation of the checked-in Rules only. It does **not** mean the Rules have been deployed to `ebank-final`, and it does not validate live project state or Admin SDK backend operations.
- T12 remains **IN PROGRESS — ANDROID / OWNER ACCEPTANCE PENDING**. The remaining gates are current-branch Android build/unit test confirmation, profile/password device tests, and Owner decision on deferred phone editing.
- No live Firestore Rules deployment is authorized by this test result. Do not begin T13 until T12 is accepted by the Owner.


### 10.13 T12 Android validation evidence clarification (2026-11-30)

- The Owner had already reported `./gradlew :app:assembleDebug` and `./gradlew :app:testDebugUnitTest` as **BUILD SUCCESSFUL** after the T12 Spark-compatible Android source migration.
- The later Emulator config/documentation correction did not change Android application source. These earlier successful Gradle results therefore remain the latest reported Android build/unit-test evidence for the T12 source.
- Together with Section 10.12, current owner-reported validation is: Firestore Rules Emulator **19/19 PASS**, Android assembleDebug **PASS**, Android testDebugUnitTest **PASS**.
- Remaining T12 gates: Customer device acceptance for profile editing and password change, plus explicit Owner decision on the deferred phone-edit scope. No live Firestore Rules deployment has been performed or authorized by these test results.


### 10.14 T12 Firestore Rules deployed to Firebase project (2026-11-30)

- Owner verified the active Firebase CLI project is `ebank-final` (project number `572197436193`) and ran `firebase deploy --only firestore:rules --project ebank-final`.
- Firebase CLI reported successful Rules compilation, release to Cloud Firestore and `Deploy complete!`.
- Scope was Firestore Rules only. This deployment did not deploy indexes, Cloud Functions, Storage Rules or Hosting.
- This supersedes the earlier roadmap statements that no production Rules deployment had occurred.
- T12 still awaits Android device verification that profile name/address writes persist, password-change device checks, and the Owner's explicit decision on the deferred phone-edit requirement. Do not start T13 until accepted.


### 10.15 T12 — Owner confirms profile edit; Change Password strength feedback repair (2026-11-30)

- Owner confirmed that profile information editing now succeeds on the Android device after the Firestore Rules release to `ebank-final`.
- A new audit found the Change Password strength meter and checklist were entirely static: four bars had no IDs, the label always said “Rất mạnh”, and five checklist checks plus the 5/5 badge were pre-marked as passed. The old Java validator also omitted the digit requirement that the UI text already stated.
- Added a shared pure Java password evaluator and connected the four meter segments, dynamic strength label, five checklist states and 5/5 badge to TextWatchers on all three password fields.
- The agreed client-side password policy is now aligned across feedback and submit validation: minimum 8 Unicode code points, uppercase + lowercase, at least one digit, at least one non-whitespace symbol, must differ from the current password, and confirmation must match.
- Submit remains disabled until all five visible checklist items pass and a current password is present. Password persistence still uses Firebase Auth reauthentication + `updatePassword`; no password is written to Firestore.
- Added 10 Android JUnit unit tests. An isolated JDK smoke check of the evaluator passed 14/14 logic cases; XML/ID/resource reference audit passed.
- Android Gradle build, JUnit task and real device Firebase Auth password-change validation have not yet run after these changes. Owner must run both Gradle commands and perform device acceptance.
- No Firebase Rules, production data, Functions, billing or deployment changed.
- T12 remains **IN PROGRESS** pending Change Password build/unit/device validation and Owner decision to accept phone editing as deferred or authorize a safe phone-alias migration. Do not start T13.


### 10.16 T12 — Password visibility toggles and mandatory re-login after password change (2026-11-30)

- Wired the current/new/confirmation eye icons to independent listeners; each toggles its own EditText between masked and visible transformation methods, restores cursor selection, updates the eye icon and accessibility content description.
- On Firebase Auth password update success, the app now invokes the existing centralized `SessionManager.logoutAndRedirectToLogin(REASON_PASSWORD_CHANGED)`. This clears local session state, cancels the timer, stops the session service, signs out Firebase Auth and launches LoginActivity with task-clearing flags.
- LoginActivity displays “Mật khẩu đã được thay đổi. Vui lòng đăng nhập bằng mật khẩu mới.”
- Failed reauthentication or password update does not sign the user out and continues to show the failure on the form.
- Source re-fetch/static audit confirms all three toggle views are clickable/focusable, all Activity XML ID references resolve, and the password-change success path uses the centralized sign-out flow.
- Gradle build/unit tests and device testing have not yet run after these changes. Owner must verify independent field toggles, task-stack clearing, new-password login, old-password rejection and wrong-current-password behavior.
- T12 remains **IN PROGRESS** pending Gradle/device acceptance and final decision on the deferred phone-edit scope. Do not start T13.


### 10.17 T12 Owner closure and T13 start (2026-11-30)

- Owner explicitly confirmed T12 is fixed and complete and authorized moving to T13. Mark T12 **OWNER CONFIRMED COMPLETE**. The earlier Sections 10.15–10.16 remain historical evidence of the work and intermediate validation state; this entry records the later Owner closure.
- Preserve the approved T12 boundary: direct Firestore self-edit is limited to `fullName` and `address`; phone remains read-only/deferred pending a safe unique `login_lookup` synchronization design; password change uses Firebase Auth reauthentication + `updatePassword`, never Firestore.
- T13 authoritative definition (workbook sheet “Lộ trình”): **Officer Home + customer list (RecyclerView + Firestore)**; planned owner TV3; effort 4; high priority; dependency T09; acceptance: Officer can see the customer list.
- T13 source audit found the Officer dashboard, role guard, navigation to customer management, Firestore-backed `getCustomers()`, search and status counters already exist on `feature/tv1-phase-1`.
- Gap: customer rows are currently built as MaterialCardViews inside a LinearLayout, not a RecyclerView. The XML contains static sample cards, but the Activity clears the container at runtime before rendering Firestore results.
- Current Rules allow active Officers to list root `users`, `accounts` and `kyc`; do not weaken these Rules or expose the collections to Customers. Keep the existing `BaseSecureActivity` Officer role guard.
- **T13 status: STARTED — EXISTING DASHBOARD / FIRESTORE LIST PARTIALLY IMPLEMENTED — RECYCLERVIEW REQUIREMENT OUTSTANDING.** Next: add a RecyclerView adapter and item layout, wire search/counters/empty/error/loading states, preserve visual design, then build/test and Owner device acceptance.
- Session 46 in `docs/TV1_PROGRESS.md` contains the detailed source audit and validation boundary. No application source, Firebase Rules, live data, deployment, or billing was changed during the documentation update. No Gradle/device test was run in Session 46.
- Keep all work on `feature/tv1-phase-1`; do not merge to `main`. Do not begin T14 until T13 is accepted by the Owner.



### 10.18 T13 — Officer customer RecyclerView implementation (2026-11-30)

- Implemented the missing RecyclerView requirement on `feature/tv1-phase-1`.
- `OfficerCustomerManagementActivity` now uses AndroidX RecyclerView + `OfficerCustomerAdapter` + `item_officer_customer.xml`; existing Firestore repository, Officer role guard, Officer navigation, search and status counters are preserved.
- Added loading, empty/no-match and error states. Removed static sample customer cards from the runtime list section.
- Added `androidx.recyclerview:recyclerview:1.4.0`.
- Reused the existing `BankDataRepository.getCustomers()` and existing Officer-only Firestore Rules. No Rules, schema, seed data or live Firebase changes were made.
- Static verification: XML tags balanced, no duplicate customer-layout IDs, Activity and Adapter IDs resolve, RecyclerView dependency and Manifest registration exist, Officer-only list Rules remain in place.
- Commits are listed in Session 47 of `docs/TV1_PROGRESS.md`; latest T13 source commit in this batch is `c175ed474442fcf0f095fcc8f3bd784c6178ee6d`.
- **T13 status: IMPLEMENTATION COMMITTED — STATIC AUDIT PASS — ANDROID BUILD / UNIT TEST / DEVICE ACCEPTANCE PENDING.**
- Owner must run `./gradlew :app:assembleDebug` and `./gradlew :app:testDebugUnitTest`, then verify Officer login → dashboard → customer list, Firestore-backed records, search, empty/error states and Customer role denial.
- Do not mark T13 complete or start T14 until Owner acceptance. Keep all work on `feature/tv1-phase-1`; do not merge to `main`.



### 10.19 T13 Owner-directed rollback and T14 seed audit/start (2026-11-30)

**T13 correction / final disposition**
- Owner's local build of the RecyclerView attempt failed at OfficerCustomerManagementActivity.java:92 because a call passed two arguments to showListMessage while the method accepted one. The unit-test task stopped at the same Java compile failure; JUnit tests did not execute.
- On feature/tv1-phase-1, restored the Activity, customer-management XML and Gradle file to the exact pre-T13 blobs; removed the temporary adapter and item layout. Re-fetch verification confirms exact baseline blob SHAs and no remaining RecyclerView dependency in these files.
- Owner accepts the original Firestore-backed Officer list as functionally complete and authorized proceeding to T14. Document the deliberate deviation: the final implementation uses dynamic MaterialCardViews in a LinearLayout, not RecyclerView, despite the workbook's implementation-detail wording. Do not reintroduce RecyclerView without a separate explicit authorization.
- Build/unit tests have not yet been rerun after rollback. The failed build output applies only to the reverted RecyclerView attempt.

**T14 — sample data seed**
- Workbook definition: sample Officer/Customer users, Checking/Saving/Mortgage accounts, sample transactions and 6–8 HCMC branch records; planned owner TV3; 2 hours; high priority; dependencies T04/T07; deliverable seed script + demo accounts.
- Existing firebase-seed implementation was audited. It declares 2 Officers, 12 Customers, 28 accounts across the three account types, 396 transactions, 72 orders, 12 KYC docs, 96 chat messages, 48 mortgage installments, 42 login aliases, 24 account-lookup docs, 12 service catalog items, 8 simulated branches, 8 banks, 4 savings rates, 16 audit logs and 1 config doc (781 Firestore documents + 14 Auth users).
- Branch addresses/coordinates are simulation data, not verified physical TDT Bank locations. The script uses stable IDs and repeatable writes, and does not delete documents outside its managed set.
- Seed is dry-run by default. Applying requires --apply, local Service Account credentials for ebank-final, and a private non-placeholder password. Existing user passwords are preserved unless RESET_DEMO_PASSWORD=true; keep it false by default.
- Hardened the script to require DEMO_EMAIL_DOMAIN=tdtbank.demo, matching the current deployed demo-only login_lookup Rules. Commit: 2be067df1a9ba111e8545dfde158c4dc8e5067a3.
- **T14 status: EXISTING SEED SOURCE AUDITED + DOMAIN GUARD ADDED — NODE SYNTAX / DRY-RUN / LIVE DEMO VALIDATION PENDING.** No --apply, Auth write, Firestore write, Rules deployment or billing change was performed.
- Detailed source audit, T13 rollback evidence, commit list, safety boundaries and Owner commands are in Session 48 of docs/TV1_PROGRESS.md.
- Owner must pull the branch, run node --check seed.js and node seed.js from firebase-seed/ (dry-run), and share the output before any live seed. Do not run node seed.js --apply until separately authorized. Do not begin T15 until T14 is validated and accepted.
- Keep all integration on feature/tv1-phase-1; do not merge to main.



### 10.20 Officer logout flow optimization (2026-11-30)

- Fixed the missing Dashboard logout control: OfficerMainActivity already bound btn_officer_logout_switch, but activity_officer_dashboard.xml previously had no matching view. Added the logout icon button using the existing binding.
- Simplified Officer Profile logout from two confirmation layers (handover sheet + shared logout dialog) to one shared confirmation. Removed the now-unused handover overlay and misleading “handover” copy. Corrected the disclaimer that claimed logout events were written to a distributed ledger; no such write was present in the inspected path.
- LogoutConfirmDialogFragment now publishes a Fragment Result after explicit confirmation. BaseSecureActivity listens during onCreate, so restored dialogs retain a working confirmation action after Activity recreation. Cancel/close/scrim continue to dismiss without signing out.
- Added a manual logout reason and neutral success Toast on LoginActivity. SessionManager now ignores duplicate logout redirects within the same process and resets the guard when a new authenticated session starts.
- The centralized security sequence remains: cancel timeout, clear local session state, stop SessionWatchService, FirebaseAuth.signOut(), then open LoginActivity with NEW_TASK + CLEAR_TASK. No protected Officer Activity should remain in the back stack.
- Session 49 in docs/TV1_PROGRESS.md records file paths, commit SHAs, static checks and the Owner device acceptance checklist.
- **Status: IMPLEMENTED — STATIC AUDIT PASS — GRADLE / JUNIT / DEVICE VALIDATION PENDING.** No Firebase Rules, Firestore data, Auth accounts, audit records, backend, billing or deployment changed.
- Owner must test logout from both Dashboard and Profile, cancel behavior, success message, Back-stack clearing and re-login; then run assembleDebug and testDebugUnitTest. Do not claim complete until these pass.


### 10.21 T25 — Customer demo deposit / withdraw (2026-11-30)

- Workbook task: "Nạp/rút tiền: UI, validate, xác nhận bằng OTP"; planned owner TV2; high priority; dependencies T24 and T23; acceptance: deposit/withdraw updates account balance.
- Branch duc audit: ActivityDepositWithdraw and ActivityReceipt provide an older interaction/receipt reference only. The old flow uses an unverified fixed 123456 OTP and mutates in-memory sample objects; it is not safe to reuse as banking logic. The branches are heavily diverged; no merge/cherry-pick was performed.
- Reused the current branch's Stitch deposit, withdraw and OTP layouts. Added CashTransactionActivity, CashTransactionOtpActivity, CashTransactionReceiptActivity, and Customer Home / Checking Detail entry points.
- Added three trusted Cloud Functions for challenge creation, OTP failed-attempt tracking and atomic execution. A recent Firebase Phone Auth token reauthentication is required; server checks active Customer ownership, verified phone, demo Checking account, amount, available balance and daily limit.
- The atomic function updates accounts.balance and accounts.availableBalance, creates one immutable transactions record, marks the OTP challenge used, creates an idempotency result, updates a server-only daily counter and appends an audit record.
- Client Firestore write permissions to financial/OTP/audit collections remain denied. No Rules changes were made.
- Scope limitation: T25 source is demo-ledger only (isDemo == true). No real cash settlement, ATM payout, VNPay or Stripe payment is claimed; those rails remain deferred to T35.
- The OTP seed setting was aligned to 60 seconds. Maximum attempts are three per transaction challenge.
- Source commits: backend 185d88a5e23b3ae5cb67816148dfb0010dbf5b81; Android 42ae217163ea41465107b36bbf1416253002519e.
- T25 status: SOURCE IMPLEMENTATION COMMITTED — STATIC/BUILD/UNIT/EMULATOR/DEVICE VALIDATION PENDING. The environment could not clone GitHub due DNS failure, so no Gradle, TypeScript, Node or Emulator tests were run and no pass is claimed.
- Owner must run app build/unit tests, Functions npm test, Firestore/Auth/Functions Emulator tests, verify Phone Auth provider/test numbers, and exercise the transaction acceptance checklist recorded in Session 50 of docs/TV1_PROGRESS.md.
- Functions have not been deployed; live data, Firestore Rules, Auth accounts and billing were not changed. Any Functions deployment must first confirm ebank-final and billing (Blaze may be required). Keep all work on feature/tv1-phase-1; do not merge to main.


### 10.22 T25 validation addendum (2026-11-30)

- Corrected the Firebase Phone Auth callback signature and TypeScript callable input/claim types.
- First-use phone linking now begins with a server-side OTP challenge. Invalid link OTP attempts are counted by the backend and subject to the same challenge limit; a second fresh challenge/OTP confirms the actual deposit or withdrawal after phone linking.
- The maximum OTP attempts are read from config/limits (seed value 3); deposit/withdraw method labels explicitly identify the demo ledger, and VNPay/Stripe/ATM external settlement remains disabled.
- Static UI ID/entry-point/Manifest checks passed. Isolated validation helper compilation and six Node tests passed 6/6. The full Functions build/test suite, Android Gradle build, Firebase Emulator and device flow are not yet verified.
- Follow-up commits are listed in Session 50 of docs/TV1_PROGRESS.md; the newest source fix is 34c39ec0e714f2075822a699eb8f7cdb276dd74.


### 10.23 T25 simplified in-app demo OTP revision (2026-11-30)

- Owner-approved simplified UX: no phone number, SMS, Firebase Phone Auth or T25 Callable Functions. A six-digit demo OTP is generated in Android and displayed in an in-app notification panel.
- OTP is valid for 60 seconds, permits three incorrect attempts, and can be regenerated with the resend action. It is a local coursework demonstration only, not a trusted production OTP.
- Added CashTransactionRepository to atomically update the customer's own ACTIVE demo Checking account (`balance` + `availableBalance`, preserving `holdAmount`) and create the matching ledger record. Withdrawal is checked against the current available balance inside the Firestore transaction.
- Firestore Rules source now pairs the account update and ledger creation using `lastTransactionId` + `getAfter()`; writes are limited to active Customers and their own ACTIVE demo Checking account. Rules have NOT been deployed.
- The three T25 Callable exports were removed from `functions/src/index.ts`; T12 `updateCustomerProfile` remains exported. Historical T25 function source files remain but are not used by the Android flow.
- No live data, Auth provider, billing or Firebase deployment was changed. Android build, JUnit, Rules Emulator and device testing are pending.
- Security boundary: in-app OTP is client-generated and can be bypassed by a modified client. This is demo-only and not suitable for real funds.
- This section supersedes the SMS/phone-link approach described in sections 10.21–10.22.


---

## 8.1. T25 acceptance update and T26 next-task handoff (2026-11-30)

### T25 — Customer demo deposit / withdraw
- Owner reports that the updated Firestore Rules were deployed successfully to `ebank-final` and the deposit confirmation now succeeds; the earlier `PERMISSION_DENIED` blocker is resolved for the tested deposit happy path.
- This does not prove all T25 cases passed. Withdrawal, insufficient funds, wrong/expired OTP, resend, concurrent/replayed requests, ledger reconciliation, and automated build/Rules tests remain unconfirmed unless separately evidenced.
- The in-app OTP is generated/verified on-device and is only a coursework demo UX check. It is not secure OTP delivery or trusted production 2FA.
- Do not run seed apply, reset balances, deploy Functions, upgrade billing, or broaden Rules as part of T25 follow-up.

### T26 — Internal transfer
- Authoritative workbook row: `Ke_hoach_Mobile_Banking_18-28_11(1).xlsx`, sheet `Lộ trình`, row 30.
- Requirement: **Chuyển tiền nội bộ: chọn tài khoản nhận, xác nhận, OTP**; 4 hours; TV2; High priority; dependencies T24 and T23; acceptance: internal transfer works correctly.
- Source audit: `activity_internal_transfer.xml`, `activity_transaction_confirmation.xml`, `activity_otp_2fa.xml` and generic transfer result layouts exist, but no InternalTransferActivity or transfer confirmation Activity exists or is registered in the Manifest. Home quick-transfer and Checking Detail transfer actions are not wired. `account_lookup` exposes accountId, ownerUid, ownerNameMasked, status and isDemo, but not account type/balance; the sender must not read another customer's account document.
- Initial implementation proposal: demo-only transfer between ACTIVE demo Checking accounts; recipient resolution through the existing `account_lookup` collection; validate source ownership, recipient account eligibility, amount, available balance and self-transfer; show confirmation; use the existing local demo OTP UX; atomically debit sender + credit recipient + create paired immutable ledger records with a shared transfer identifier.
- Security must be enforced by narrowly scoped Firestore Rules that validate the complete atomic transfer pair and both account before/after balances. Do not add broad client writes or change unrelated Rules. Client OTP remains bypassable and must not be called trusted 2FA.
- No external bank integration, settlement, transfer fee charging, or production-money behavior is included in this demo scope unless separately specified and backed by a trusted service.
- Work only on `feature/tv1-phase-1`; do not merge to `main`. No live Rules deployment until the Owner reviews and explicitly approves it.


### T26 source audit update — 2026-11-30
- The current branch has the UI layouts but no Java Activity/repository implementation for internal transfer; no Manifest registration or Home/Checking Detail entry point currently completes the flow.
- Recipient lookup documents provide only masked identity and account reference metadata. Do not expose recipient balances by loosening account read Rules.
- T26 implementation must preserve T25 and validate a paired debit/credit + paired ledger write atomically. New Rules need Emulator tests; live deployment is a separate Owner-approved action.


### T26 implementation update — 2026-11-30
- The internal transfer flow is now wired in source on `feature/tv1-phase-1`: form + recipient lookup, confirmation, shared local demo OTP, atomic transfer repository, and success receipt.
- Firestore Rules source now permits only the exact paired demo transfer: sender debit, recipient increment, and matching TRANSFER_OUT / TRANSFER_IN ledger documents. The recipient's private account read remains denied.
- Rules Emulator tests were added for valid paired transfer, incomplete-pair rejection, and lookup privacy.
- Static checks passed for Java delimiter balance, XML tag balance, corresponding layout IDs and Manifest registrations.
- No Gradle build, JUnit, Rules Emulator or device test has been run. No live Rules deployment or Firebase data mutation has occurred.
- T26 remains **validation pending**. Use the local commands in Session 53 of `TV1_PROGRESS.md`; deploy Rules only after Owner review and explicit approval.


---

## 8.2. T26/T27 Owner acceptance and T28 Officer rate management (2026-12-01)

### T26 — Internal transfer
- Owner confirms the internal transfer task is complete.
- Owner's Firebase CLI output confirms T26 Firestore Rules were compiled and released to `ebank-final`.
- Keep transfer and local OTP labeled demo-only; no real-money banking or production-grade 2FA is implied.

### T27 — Transaction history
- Owner confirms the transaction-history feature was tested and filtering works successfully.
- Mark complete based on Owner confirmation; do not infer additional unreported automated or edge-case coverage.

### T28 — Officer updates savings interest rates
- Workbook definition: Officer edits saving rates, persists to Firestore and writes an audit log; dependencies T13 and T20; acceptance: Customer sees the new rate.
- The old Officer screen already displayed active `rates` records but was read-only. T28 adds edit actions for 1, 3, 6 and 12 months, a mandatory reason, and a Firestore repository that atomically updates the rate with an immutable audit entry.
- Firestore Rules only permit an active Officer to update an active demo SAVING rate when the matching before/after audit log is created in the same atomic transaction. Customer remains read-only.
- Rate input guardrail: 1–3000 bps (0.01%–30.00% per year), demo-only.
- Customer SavingDetail reloads its account and its referenced active rate when opened again, so it should display the new rate and recalculated monthly estimate for accounts with the changed rateId.
- All demo savings accounts sharing the edited rateId will reflect the new current rate. Production banking would require rate versioning / contractual rate snapshots.

**Status:** T28 source and six Rules Emulator test cases committed on `feature/tv1-phase-1`; Gradle, JUnit, Emulator and device acceptance pending. T28 Rules are source-only and have not been deployed to `ebank-final`. Deploy only after the Emulator suite passes and the Owner approves.
See `docs/T26_T27_COMPLETION_T28_HANDOFF.md` for exact files and commands.

---

## 8.3. T29 face challenge and T30 high-value transaction authorization (2026-12-01)

### T29 — CameraX + ML Kit face interaction challenge
- Workbook row 33 requires front-camera capture, face detection and a simple blink/head-turn sequence.
- TV1 already had CameraX Preview/ImageAnalysis/ImageCapture and ML Kit Face Detection with eye classification/head yaw. The existing FaceChallengeState enforces face alignment, blink close/open, head turn and return-forward before capture.
- This update adds an explicit transaction-authorization result to the face Activity. A successful result is returned only after challenge completion and image capture; a canceled or failed activity returns no success.
- Customer Profile already links to the camera Activity. Camera permission and Gradle dependencies were already present.
- Capture remains temporary in app cache and is deleted when the Activity exits. No Storage upload or identity/CCCD match is implemented.
- Four existing FaceChallengeState JUnit tests cover the state machine.

### T30 — Face check for high-value transactions
- Workbook row 34 requires a configurable threshold and blocks a high-value transaction until face check passes.
- Shared OTP Activity loads config/limits.highValueThreshold (seed default 10,000,000 VND). Amounts greater than or equal to the threshold must complete the T29 camera challenge before the in-app OTP is generated. Missing/invalid/unreadable threshold and canceled/failed face challenge stop the transaction.
- Cash transaction and paired internal-transfer ledger records now persist faceVerified. Rules enforce false below the configured threshold, true at/above it, and equal flags across paired transfer records.
- Seven Rules Emulator cases cover cash/transfer high-value checks, exact threshold inclusivity and preservation of low-value behavior.

**Status:** T29/T30 source implemented and integrated on feature/tv1-phase-1; static audit passed. Android build, JUnit run, Firestore Emulator and device acceptance remain pending. Do not deploy T28/T30 Rules before the Rules Emulator passes and the Owner approves.

**Demo security limitation:** the client-side CameraX/ML Kit challenge and Firestore boolean are not trusted proof of identity or anti-spoofing. A modified APK can forge the flag. This is for fabricated coursework demo accounts only, not real funds or production banking. See docs/T29_T30_FACE_SECURITY_HANDOFF.md for detailed scope, commands and acceptance steps.


### T29/T30 validation update — Owner report (2026-12-01)
- `:app:assembleDebug`: **BUILD SUCCESSFUL** on the Owner's Windows environment.
- `:app:testDebugUnitTest`: **BUILD SUCCESSFUL** on the Owner's Windows environment.
- Firestore Rules Emulator and physical-device face/transaction acceptance remain pending.
- No Firebase deploy completion output was supplied. Treat T28/T30 Rules as not confirmed deployed. Run `npm test` from `firestore-tests` before Rules deployment.

### T30 flow correction — Owner request (2026-12-01)
- High-value transactions (amount >= config/limits.highValueThreshold) now execute immediately after successful T29 face challenge and image capture; no local demo OTP is generated or requested.
- Low-value transactions retain the existing local demo OTP.
- Ledger flags are mutually exclusive: high-value face path stores faceVerified=true, otpVerified=false; low-value OTP path stores faceVerified=false, otpVerified=true.
- Firestore Rules enforce the mutually exclusive flags and configured threshold. Added two negative Rules tests for conflicting high-value OTP flags.
- Source and Rules correction committed on feature/tv1-phase-1; post-correction Gradle, JUnit, Rules Emulator and device acceptance remain pending. Do not deploy Rules until Emulator tests pass and Owner approves.

---

## 8.4. T31 interbank transfer simulation and T32 shared result (2026-12-01)

### T31 — Interbank transfer (simulation)
- The workbook defines T31 as a bank-list/bank-code/fee/OTP flow and accepts a successful simulated interbank transfer. It does not supply a real bank/Napas integration contract.
- Customer Home now opens a transfer chooser for internal TDT transfer or interbank simulation. The interbank form loads the signed-in Customer's own ACTIVE Checking account, reads the bank catalog, supports a fallback demo list, displays bank code and demo fee, validates the 6–20 digit destination account and checks amount + fee against available balance.
- Low-value requests use the existing in-app demo OTP. Requests at/above the configured T30 threshold use the existing face challenge and complete without OTP after face success.
- The interbank path returns a SIM-IBK result reference but does not write account balances or transaction ledger records. It does not contact an external bank or Napas. The fallback fee is a coursework placeholder, not a quoted bank tariff.

### T32 — Shared transaction result/receipt
- The shared TransactionResultActivity now receives T31 interbank simulation, T25 deposit/withdraw and T26 internal-transfer results.
- Success/failure values are data-bound into the shared layouts. The screen supports reference copy, text sharing and PDF receipt save through Android's document picker.
- Demo labels now avoid implying real interbank settlement, PCI-DSS certification or TDT Shield insurance.

**Status:** T31/T32 source implemented on feature/tv1-phase-1. Android build, unit tests and device acceptance are pending. No Firestore Rules, live Firebase data, Functions, Storage or external-bank integration changed. See Session 62 in docs/TV1_PROGRESS.md for file list and validation boundary.

---

## Owner decision — Spark-only demo delivery (2026-12-02)

These decisions supersede the original T35/T36/T37 delivery approach where it conflicts with the Project Owner's instructions.

1. **Firebase plan and backend boundary**
   - Project Owner uses Firebase Spark and will not upgrade to Blaze for this project phase.
   - Do not deploy or depend on Cloud Functions, paid Firebase Storage, VNPay/Stripe gateways, external bank rails, real SMS OTP or other paid external services for T35/T36.
   - Continue using Firebase Authentication and Cloud Firestore within Spark quotas for existing demo accounts and pre-seeded structured data.
   - Use Firestore for queryable records such as service catalogue, mock bill lookups, provider options and demo configuration. Firebase Storage is binary object storage, not a structured database; do not make T35/T36 depend on it. Use local Android resources for static demo images/icons.
   - Load pre-seeded data and present it in the UI. Do not invent real-world provider responses or claim actual payment settlement.

2. **T35 — data-driven payment demonstration**
   - Replace Stripe/VNPay sandbox integration with an in-app payment-provider simulation driven by pre-seeded Firestore data.
   - Support deterministic demo outcomes (e.g. success, pending, failure/cancel) without any external gateway request.
   - A successful demo top-up may update only an explicitly marked `isDemo == true` Checking account using the existing tightly constrained Firestore transaction + Security Rules pattern. Never mutate a non-demo account or represent the result as real money settlement.
   - No Cloud Function is required for this demo path. Do not loosen Rules broadly; any new write path must have narrow ownership, state, amount, idempotency and atomic-pair validation plus Emulator Rules tests.

3. **T36 — data-driven utility payment demonstration**
   - Keep T38 (electricity/water mock bill lookup and payment UI) as a prerequisite, together with T23's reusable OTP interaction.
   - Retrieve pre-seeded providers, bill/customer-code examples, periods, amounts and statuses from Firestore. No real utility provider API is called.
   - OTP is clearly labeled as a demo interaction, not a real SMS/production 2FA factor.
   - Utility payment history and any demo ledger effect must be persisted only through a narrowly validated demo-only route or local app storage. Do not directly mutate canonical/non-demo balances, and do not create trusted financial state from an unverified client result.

4. **T37 — downloadable APK delivery**
   - Replace the original AAB + Google Play Internal Testing requirement with a signed Android APK that the Project Owner can distribute for direct download and installation.
   - Build and verify a release APK after the agreed functionality passes regression checks. Keep the signing keystore and passwords outside Git; deliver the APK as a downloadable artifact/release asset.
   - Google Play Console/Internal Testing is not a dependency for this revised T37 scope.

5. **Deferred work**
   - Defer the broader Local Demo/Cloud build-variant cleanup, Emulator data export/import workflow and final demo packaging polish until the main feature set is complete and stable, as requested by the Project Owner.
   - These decisions change implementation scope; they do not mark T33/T34/T35/T36/T37/T38 as complete. Preserve existing task dependencies and test gates.

---

## T35 — Firestore-driven demo payment provider (2026-12-02)

- Added a standalone `firebase-seed/seed-payment-providers.js` script. Dry-run is the default; `--apply` writes only `config/payment_providers` and does not touch Firebase Auth, users, accounts, balances or transactions.
- The seeded config contains three fictional demo providers (TDT QR Demo, TDT Card Demo, TDT Wallet Demo), each with deterministic SUCCESS, PENDING, FAILED and CANCELLED scenarios. No real provider API is called.
- Replaced the unused payment gateway layout with the customer demo provider/scenario selector and added `PaymentGatewayActivity`.
- Customer deposit now opens the gateway selector. Non-success outcomes show their simulated status without writing a ledger entry. SUCCESS advances to the existing T23/T30 demo authorization path.
- Reused the existing atomic T25 `CashTransactionRepository` path. It still checks ownership, ACTIVE Checking type and `isDemo == true`; the ledger description now records the selected demo provider name. Existing Firestore Rules already allow active users to read `config`, and the existing cash transaction rules continue to validate the balance/ledger pair. No Rules change was made.
- Added the Activity to the Manifest and documented the isolated seed commands in `firebase-seed/README.md`.

**Status:** T35 source implementation committed to `feature/tv1-phase-1`. JavaScript seeder syntax, package JSON, gateway layout IDs and Manifest registration passed static checks. The seed has **not** been applied to Firebase. Android Gradle build, JUnit, Firestore Emulator/Rules and physical-device acceptance remain pending. Do not mark T35 complete until those checks pass.

**Owner validation:** from the repository root run `cd firebase-seed`, `npm install` (only if dependencies are not installed), `npm run payment-demo:dry`, inspect the target project, then explicitly run `npm run payment-demo:apply`. Return to the repository root and run `./gradlew :app:assembleDebug` and `./gradlew :app:testDebugUnitTest`, followed by device checks for all four outcomes and balance/ledger reconciliation.

## Project Owner execution update — 2026-12-02 (T35 → T38)

- Owner accepted T35 after reporting all four demo payment outcomes (SUCCESS, PENDING, FAILED, CANCELLED) behave correctly. Android `:app:assembleDebug` and `:app:testDebugUnitTest` were Owner-reported **BUILD SUCCESSFUL**.
- Execution now follows the dependency chain **T35 → T38 → T36 → T37**. T38 is the electricity/water BILL order lookup and demo payment prerequisite for T36's utility OTP/history.
- T38 source has been added on `feature/tv1-phase-1`: Firestore-seeded sample orders in the canonical `orders` collection, dynamic Electricity/Water screen bindings, Customer Utilities navigation, an atomic demo Checking debit + order PAID transition + BILL ledger row, and narrow matching Firestore Rules.
- T38 seed script is isolated and opt-in: `cd firebase-seed && npm run utility-bills:dry`; only after reviewing the project and dry-run, `npm run utility-bills:apply`. It creates missing T38 demo orders only; it does not rewrite existing customer/account/ledger data.
- T38 validation is pending. Do not deploy `firestore.rules` until `cd firestore-tests && npm test` passes. Do not mark T38 complete until Android build/unit tests, Rules Emulator tests, seed result and device scenarios are confirmed.
- T36 must add its demo OTP gate and utility payment history after T38 acceptance. T37 remains direct-download signed APK, after the feature set is stable.
- Keep Firebase Spark-only constraints: no Cloud Functions deployment, no Storage dependency, no Stripe/VNPay/live utility provider, and no billing upgrade. The T38 bill/payment path is explicitly limited to pre-seeded demo orders and demo Checking accounts.
