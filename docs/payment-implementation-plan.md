# Thanh toán — Kế hoạch triển khai chi tiết (v1.0, 2026-10-27)

> ⚠️ **Đã được thay bằng [`payment-implementation-plan-v2.md`](payment-implementation-plan-v2.md).** Giữ file này chỉ để tham khảo code mẫu/SQL chi tiết. Khi khác nhau, **v2 thắng** — đặc biệt: trạng thái `CANCELLED` (v2 dùng `cancel_requested_at`, thêm `REVIEW_REQUIRED`), bảng `post_publication_terms`, unique ledger theo term, diễn giải mã QueryDR, profile MOCK, đường dẫn seed, migration `paid_until`. Từ v2.2 **không còn đơn vị credit**: ví tính bằng tiền đồng, `service_prices` → `post_packages` (gói đăng tin ưu đãi), lượt miễn phí → gói Dùng thử 0đ.

> Đi kèm [`payment-design.md`](payment-design.md) (đề xuất, lý do chọn). File này là **việc cần làm**: từng bước, từng file, từng test.
>
> Hướng đã chốt: **VNPay sandbox + cổng MOCK**, **ví credit theo Company**, GĐ1 = **phí đăng tin**, GĐ2 = tin nổi bật.
> Các giá trị mặc định ghi ở [mục 1](#1-quyết-định--giá-trị-mặc-định) — đổi được qua config/DB, không cần sửa code.

---

## Mục lục

0. [Tổng quan & thứ tự](#0-tổng-quan--thứ-tự)
1. [Quyết định & giá trị mặc định](#1-quyết-định--giá-trị-mặc-định)
2. [P0 — Chuẩn bị](#p0--chuẩn-bị-05-ngày)
3. [P1 — Database & entity](#p1--database--entity-1-ngày)
4. [P2 — Ví & sổ cái](#p2--ví--sổ-cái-1-ngày)
5. [P3 — VNPay client](#p3--vnpay-client-1-ngày)
6. [P4 — Đơn thanh toán & API nhà tuyển dụng](#p4--đơn-thanh-toán--api-nhà-tuyển-dụng-1-ngày)
7. [P5 — IPN, Return URL, cổng MOCK](#p5--ipn-return-url-cổng-mock-15-ngày)
8. [P6 — Job đối soát](#p6--job-đối-soát-05-ngày)
9. [P7 — Thu phí đăng tin](#p7--thu-phí-đăng-tin-1-ngày)
10. [P8 — Admin](#p8--admin-15-ngày)
11. [P9 — Email, tài liệu FE, E2E, demo](#p9--email-tài-liệu-fe-e2e-demo-1-ngày)
12. [GĐ2 — Tin nổi bật & mở rộng](#gđ2--tin-nổi-bật--mở-rộng)
13. [Kịch bản kiểm thử tổng](#13-kịch-bản-kiểm-thử-tổng)
14. [Rủi ro & cách xử lý](#14-rủi-ro--cách-xử-lý)
15. [Checklist hoàn thành GĐ1](#15-checklist-hoàn-thành-gđ1)

---

## 0. Tổng quan & thứ tự

```text
P0 Chuẩn bị ─▶ P1 DB/entity ─▶ P2 Ví/ledger ─┬─▶ P4 Đơn + API HR ─▶ P5 IPN/Return/MOCK ─▶ P6 Đối soát ─┐
                              P3 VNPay client ┘                                                     ├─▶ P8 Admin ─▶ P9 Email/Docs/E2E
                                                 P2 ─────────────▶ P7 Thu phí đăng tin ──────────────┘
```

| Bước | Nội dung | Ước lượng | Phụ thuộc |
|---|---|---|---|
| P0 | Đăng ký sandbox, env, nhánh, tunnel | 0.5 ngày | — |
| P1 | Liquibase + entity + repository + seed | 1 ngày | P0 |
| P2 | `WalletService` + sổ cái | 1 ngày | P1 |
| P3 | `VnPaySigner`, `VnPayClient` (tạo URL, verify, QueryDR) | 1 ngày | P0 (song song P1/P2) |
| P4 | Tạo/huỷ/xem đơn, API ví cho HR | 1 ngày | P2, P3 |
| P5 | IPN, Return URL, `PaymentResultProcessor`, cổng MOCK, log cổng | 1.5 ngày | P4 |
| P6 | `PaymentReconcileJob` (QueryDR + EXPIRED) | 0.5 ngày | P5 |
| P7 | Trừ credit khi active tin, hạn mức miễn phí, `paid_until` | 1 ngày | P2 (song song P3–P6) |
| P8 | Admin: gói, bảng giá, đơn, ví, điều chỉnh, thống kê | 1.5 ngày | P5, P7 |
| P9 | Email, `payment-api.md`, Postman, E2E, kịch bản demo | 1 ngày | tất cả |
| **Tổng GĐ1** | | **~10 ngày công** | |

Nhánh: `feature/2026xxxx_Payment` tách từ `dev` (giống `feature/20261015_Interview`). Mỗi bước P* là 1 commit (hoặc vài commit nhỏ), build + test xanh trước khi sang bước sau.

---

## 1. Quyết định & giá trị mặc định

| # | Quyết định | Giá trị | Đổi ở đâu |
|---|---|---|---|
| D1 | Cổng | `VNPAY` (sandbox) + `MOCK` (chỉ bật khi dev/test/demo dự phòng) | `app.payment.mock.enabled` |
| D2 | Mô hình | Ví credit gắn `company_id`; **1 credit = 1.000đ** (chỉ để hiển thị, giá thật lấy từ gói) | — |
| D3 | Phạm vi GĐ1 | Nạp credit + **phí đăng tin**. Tin nổi bật sang GĐ2 | — |
| D4 | Miễn phí | Mỗi công ty được **2 lần đăng tin miễn phí** (cấp khi tạo ví) | `app.payment.free-post-quota` |
| D5 | Gói credit (seed) | `STARTER` 100.000đ → 100 credit · `STANDARD` 500.000đ → 500 + 50 bonus ⭐ · `PRO` 1.000.000đ → 1.000 + 200 bonus | Admin CRUD |
| D6 | Giá đăng tin (seed) | `POST_PUBLISH_15D` 30 credit · `POST_PUBLISH_30D` 50 credit (mặc định) · `POST_PUBLISH_60D` 90 credit | Admin CRUD |
| D7 | Thời điểm thu phí | Khi tin chuyển sang `ACTIVE` mà **không còn thời gian đã trả** (`paid_until` null hoặc ≤ now). Mở lại tin `CLOSED` khi còn hạn → **không** thu | — |
| D8 | Hạn đơn | Đơn `PENDING` hết hạn sau **15 phút** (`vnp_ExpireDate`) | `app.payment.order-expire-minutes` |
| D9 | Chống spam đơn | Tối đa **3 đơn PENDING** cùng lúc / công ty | `app.payment.max-pending-orders` |
| D10 | Hoàn credit | GĐ1 không hoàn. GĐ2: hoàn khi admin `REJECTED` tin trong 24h đầu | — |
| D11 | Khoá dữ liệu | `SELECT … FOR UPDATE` trên đơn / ví / tin (giống `PostPublicationPolicy.lockPost`) + `CHECK (balance >= 0)` ở DB | — |

---

## P0 — Chuẩn bị (0.5 ngày)

### Việc làm
1. **Đăng ký VNPay sandbox** tại http://sandbox.vnpayment.vn/devreg/ → nhận email chứa `vnp_TmnCode`, `vnp_HashSecret`, tài khoản merchant admin sandbox, thẻ test.
2. **Gửi IPN URL cho VNPay** (theo hướng dẫn trong email / merchant admin): `https://<domain-api>/api/v1/webhooks/vnpay/ipn`. Phải là HTTPS public.
3. **Tunnel cho local** (khi cần test IPN trên máy): `cloudflared tunnel --url http://localhost:8080` → dùng URL `https://xxx.trycloudflare.com`. Nếu IPN URL đã đăng ký là server deploy thì test IPN thật trên server, còn local dùng MOCK + QueryDR.
4. **Biến môi trường** — thêm vào `.env.example` (không commit `.env`):
   ```dotenv
   # Payment
   PAYMENT_FREE_POST_QUOTA=2
   PAYMENT_ORDER_EXPIRE_MINUTES=15
   PAYMENT_MAX_PENDING_ORDERS=3
   PAYMENT_RESULT_URL=https://web.phhjob.click/employer/payment/result
   PAYMENT_RECONCILE_INTERVAL=5m
   PAYMENT_MOCK_ENABLED=false
   VNPAY_TMN_CODE=
   VNPAY_HASH_SECRET=
   VNPAY_PAY_URL=https://sandbox.vnpayment.vn/paymentv2/vpcpay.html
   VNPAY_API_URL=https://sandbox.vnpayment.vn/merchant_webapi/api/transaction
   VNPAY_RETURN_URL=https://<domain-api>/api/v1/payments/vnpay/return
   VNPAY_TIMEOUT=10s
   ```
5. **`application.yml`** — thêm khối:
   ```yaml
   app:
     payment:
       free-post-quota: ${PAYMENT_FREE_POST_QUOTA:2}
       order-expire-minutes: ${PAYMENT_ORDER_EXPIRE_MINUTES:15}
       max-pending-orders: ${PAYMENT_MAX_PENDING_ORDERS:3}
       result-url: ${PAYMENT_RESULT_URL:https://web.phhjob.click/employer/payment/result}
       reconcile-interval: ${PAYMENT_RECONCILE_INTERVAL:5m}
       mock:
         enabled: ${PAYMENT_MOCK_ENABLED:false}
       vnpay:
         tmn-code: ${VNPAY_TMN_CODE:}
         hash-secret: ${VNPAY_HASH_SECRET:}
         pay-url: ${VNPAY_PAY_URL:https://sandbox.vnpayment.vn/paymentv2/vpcpay.html}
         api-url: ${VNPAY_API_URL:https://sandbox.vnpayment.vn/merchant_webapi/api/transaction}
         return-url: ${VNPAY_RETURN_URL:}
         version: 2.1.0
         locale: vn
         order-type: other
         timeout: ${VNPAY_TIMEOUT:10s}
   ```
6. Kiểm tra server đứng sau reverse proxy đã có `SERVER_FORWARD_HEADERS_STRATEGY=framework` (đã có trong `.env.example`) → `request.getRemoteAddr()` trả IP thật để điền `vnp_IpAddr`.

### Xong khi
- Có TmnCode/HashSecret trong `.env` local + server; mở được trang merchant admin sandbox.
- App vẫn khởi động bình thường với cấu hình mới để trống (chưa có code dùng).

---

## P1 — Database & entity (1 ngày)

### 1.1 Liquibase

Thêm `src/main/resources/db/changelog/changes/0034-create-payments.yaml` và include vào cuối `db.changelog-business.yaml`. Viết SQL thuần giống `0030-create-interviews.yaml`.

```sql
-- Gói credit bán cho nhà tuyển dụng
CREATE TABLE payment_packages (
  id BIGSERIAL PRIMARY KEY,
  code VARCHAR(50) NOT NULL,
  name VARCHAR(100) NOT NULL,
  description TEXT,
  price_vnd BIGINT NOT NULL,
  credits BIGINT NOT NULL,
  bonus_credits BIGINT NOT NULL DEFAULT 0,
  sort_order INT NOT NULL DEFAULT 0,
  recommended BOOLEAN NOT NULL DEFAULT FALSE,
  active BOOLEAN NOT NULL DEFAULT TRUE,
  version BIGINT NOT NULL DEFAULT 0,
  created_by VARCHAR(100), created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
  last_modified_by VARCHAR(100), last_modified_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
  is_deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT ck_payment_packages_price CHECK (price_vnd >= 10000 AND price_vnd < 1000000000),
  CONSTRAINT ck_payment_packages_credits CHECK (credits > 0 AND bonus_credits >= 0)
);
CREATE UNIQUE INDEX uk_payment_packages_code ON payment_packages(code) WHERE NOT is_deleted;

-- Bảng giá dịch vụ tiêu credit
CREATE TABLE service_prices (
  id BIGSERIAL PRIMARY KEY,
  code VARCHAR(50) NOT NULL,
  service_type VARCHAR(30) NOT NULL,
  name VARCHAR(100) NOT NULL,
  duration_days INT NOT NULL,
  credits BIGINT NOT NULL,
  is_default BOOLEAN NOT NULL DEFAULT FALSE,
  sort_order INT NOT NULL DEFAULT 0,
  active BOOLEAN NOT NULL DEFAULT TRUE,
  version BIGINT NOT NULL DEFAULT 0,
  created_by VARCHAR(100), created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
  last_modified_by VARCHAR(100), last_modified_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
  is_deleted BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT ck_service_prices_type CHECK (service_type IN ('POST_PUBLISH','POST_FEATURED')),
  CONSTRAINT ck_service_prices_values CHECK (duration_days BETWEEN 1 AND 365 AND credits >= 0)
);
CREATE UNIQUE INDEX uk_service_prices_code ON service_prices(code) WHERE NOT is_deleted;
CREATE UNIQUE INDEX uk_service_prices_default ON service_prices(service_type)
  WHERE is_default AND active AND NOT is_deleted;

-- Ví credit, 1 ví / công ty
CREATE TABLE wallets (
  id BIGSERIAL PRIMARY KEY,
  company_id BIGINT NOT NULL REFERENCES companies(id),
  balance BIGINT NOT NULL DEFAULT 0,
  free_posts_remaining INT NOT NULL DEFAULT 0,
  version BIGINT NOT NULL DEFAULT 0,
  created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
  last_modified_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT uk_wallets_company UNIQUE (company_id),
  CONSTRAINT ck_wallets_balance CHECK (balance >= 0),
  CONSTRAINT ck_wallets_free_posts CHECK (free_posts_remaining >= 0)
);

-- Đơn nạp credit qua cổng
CREATE TABLE payment_orders (
  id BIGSERIAL PRIMARY KEY,
  code VARCHAR(32) NOT NULL,
  company_id BIGINT NOT NULL REFERENCES companies(id),
  wallet_id BIGINT NOT NULL REFERENCES wallets(id),
  created_by_user_id BIGINT NOT NULL REFERENCES users(id),
  package_id BIGINT NOT NULL REFERENCES payment_packages(id),
  package_code VARCHAR(50) NOT NULL,          -- snapshot
  package_name VARCHAR(100) NOT NULL,         -- snapshot
  amount_vnd BIGINT NOT NULL,                 -- snapshot giá
  credits BIGINT NOT NULL,                    -- snapshot credit gốc
  bonus_credits BIGINT NOT NULL DEFAULT 0,    -- snapshot bonus
  gateway VARCHAR(20) NOT NULL,
  status VARCHAR(20) NOT NULL,
  payment_url TEXT,
  gateway_create_date VARCHAR(14),            -- vnp_CreateDate, cần cho QueryDR
  client_ip VARCHAR(64),
  expires_at TIMESTAMPTZ NOT NULL,
  gateway_txn_no VARCHAR(50),                 -- vnp_TransactionNo
  bank_code VARCHAR(30),
  card_type VARCHAR(30),
  response_code VARCHAR(10),                  -- vnp_ResponseCode
  transaction_status VARCHAR(10),             -- vnp_TransactionStatus
  gateway_pay_date VARCHAR(14),               -- vnp_PayDate
  completed_by VARCHAR(20),                   -- IPN | QUERYDR | MOCK | USER_CANCEL | SYSTEM
  paid_at TIMESTAMPTZ,
  finished_at TIMESTAMPTZ,
  last_queried_at TIMESTAMPTZ,
  query_attempts INT NOT NULL DEFAULT 0,
  note VARCHAR(500),
  version BIGINT NOT NULL DEFAULT 0,
  created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
  last_modified_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT uk_payment_orders_code UNIQUE (code),
  CONSTRAINT ck_payment_orders_gateway CHECK (gateway IN ('VNPAY','MOCK')),
  CONSTRAINT ck_payment_orders_status CHECK (status IN ('PENDING','SUCCESS','FAILED','CANCELLED','EXPIRED')),
  CONSTRAINT ck_payment_orders_amount CHECK (amount_vnd > 0 AND credits > 0 AND bonus_credits >= 0)
);
CREATE INDEX idx_payment_orders_company_created ON payment_orders(company_id, created_at DESC);
CREATE INDEX idx_payment_orders_pending ON payment_orders(created_at) WHERE status = 'PENDING';

-- Sổ cái credit: append-only
CREATE TABLE wallet_ledger_entries (
  id BIGSERIAL PRIMARY KEY,
  wallet_id BIGINT NOT NULL REFERENCES wallets(id),
  company_id BIGINT NOT NULL REFERENCES companies(id),
  entry_type VARCHAR(20) NOT NULL,
  amount BIGINT NOT NULL,                     -- có dấu: + cộng, - trừ, 0 = dùng lượt miễn phí
  balance_after BIGINT NOT NULL,
  service_code VARCHAR(50),                   -- VD POST_PUBLISH_30D
  ref_type VARCHAR(30),                       -- PAYMENT_ORDER | EMPLOYER_POST | ADMIN
  ref_id BIGINT,
  description VARCHAR(255),
  reason VARCHAR(500),
  created_by_user_id BIGINT REFERENCES users(id),
  created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT ck_ledger_type CHECK (entry_type IN ('TOPUP','SPEND','FREE_USE','REFUND','ADJUST_PLUS','ADJUST_MINUS')),
  CONSTRAINT ck_ledger_sign CHECK (
       (entry_type IN ('TOPUP','REFUND','ADJUST_PLUS') AND amount > 0)
    OR (entry_type IN ('SPEND','ADJUST_MINUS') AND amount < 0)
    OR (entry_type = 'FREE_USE' AND amount = 0)),
  CONSTRAINT ck_ledger_balance CHECK (balance_after >= 0)
);
CREATE INDEX idx_ledger_wallet_created ON wallet_ledger_entries(wallet_id, created_at DESC);
-- Một đơn chỉ được cộng tiền đúng 1 lần (chốt chặn cuối cho IPN lặp)
CREATE UNIQUE INDEX uk_ledger_topup_order ON wallet_ledger_entries(ref_id)
  WHERE entry_type = 'TOPUP' AND ref_type = 'PAYMENT_ORDER';

-- Chặn UPDATE/DELETE sổ cái ở tầng DB
CREATE FUNCTION wallet_ledger_append_only() RETURNS trigger AS $$
BEGIN RAISE EXCEPTION 'wallet_ledger_entries is append-only'; END; $$ LANGUAGE plpgsql;
CREATE TRIGGER trg_wallet_ledger_append_only BEFORE UPDATE OR DELETE ON wallet_ledger_entries
  FOR EACH ROW EXECUTE FUNCTION wallet_ledger_append_only();

-- Log thô mọi callback/truy vấn cổng (debug + demo)
CREATE TABLE payment_gateway_logs (
  id BIGSERIAL PRIMARY KEY,
  gateway VARCHAR(20) NOT NULL,
  kind VARCHAR(20) NOT NULL,                  -- IPN | RETURN | QUERYDR
  order_code VARCHAR(32),
  payload TEXT NOT NULL,
  signature_valid BOOLEAN,
  result_code VARCHAR(10),
  result_message VARCHAR(255),
  created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_payment_gateway_logs_order ON payment_gateway_logs(order_code, created_at);
```

> Lưu ý Liquibase: khối `CREATE FUNCTION … $$` cần `splitStatements: false` (hoặc tách changeset riêng với `endDelimiter`).

**Seed** (changeset riêng `0034-seed-payment-catalog`): 3 gói D5 + 3 giá D6, `POST_PUBLISH_30D` là `is_default = true`.

Thêm `0035-post-paid-until.yaml`:
```sql
ALTER TABLE employer_posts ADD COLUMN paid_until TIMESTAMPTZ;
-- Tin đã đăng trước khi có thanh toán: coi như đã trả đến expire_date (không thu hồi)
UPDATE employer_posts SET paid_until = COALESCE(expire_date, NOW() + INTERVAL '30 days')
 WHERE status <> 'DRAFT' AND NOT is_deleted;
```

### 1.2 Package Java

```text
org.backend.payment
├── config/        PaymentProperties, VnPayProperties
├── controller/    EmployerPaymentController, EmployerWalletController,
│                  VnPayCallbackController, MockPaymentController,
│                  AdminPaymentPackageController, AdminServicePriceController,
│                  AdminPaymentOrderController, AdminWalletController, AdminPaymentStatsController
├── dto/request/   CreatePaymentOrderRequest, PaymentOrderFilterRequest, LedgerFilterRequest,
│                  PaymentPackageRequest, ServicePriceRequest, WalletAdjustRequest, MockCompleteRequest
├── dto/response/  PaymentPackageResponse, ServicePriceResponse, PaymentOrderResponse,
│                  CreatePaymentOrderResponse, WalletResponse, LedgerEntryResponse,
│                  PublishQuoteResponse, PaymentStatsResponse, VnPayIpnResponse
├── entity/        PaymentPackage, ServicePrice, Wallet, PaymentOrder, WalletLedgerEntry, PaymentGatewayLog
├── enums/         PaymentGatewayType, PaymentOrderStatus, LedgerEntryType, LedgerRefType,
│                  ServiceType, PaymentCompletionSource, GatewayLogKind
├── event/         PaymentSucceededEvent, PaymentEmailListener
├── gateway/       PaymentGatewayClient, GatewayCreateRequest, GatewayPaymentResult, GatewayQueryResult
│   ├── vnpay/     VnPayClient, VnPaySigner, VnPayConstant, VnPayParams
│   └── mock/      MockPaymentGatewayClient
├── job/           PaymentReconcileJob
├── permissions/   PaymentPermission
├── repository/    PaymentPackageRepository, ServicePriceRepository, WalletRepository,
│                  PaymentOrderRepository, WalletLedgerEntryRepository, PaymentGatewayLogRepository
└── service/       WalletService(+impl), PaymentOrderService(+impl), PaymentResultProcessor,
                   PaymentCatalogService(+impl), PostPublishingChargeService,
                   AdminPaymentService(+impl), PaymentStatsService
```

### 1.3 Entity — lưu ý
- `PaymentPackage`, `ServicePrice` kế thừa `SoftDeleteEntity`.
- `Wallet`, `PaymentOrder`, `WalletLedgerEntry`, `PaymentGatewayLog` **không** soft-delete (dữ liệu tài chính không xoá).
- Liên kết sang `Company`, `User`, `PaymentPackage` lưu **`Long` id**, không dùng `@ManyToOne`. Lý do: Hibernate 6.6 không cho to-one LAZY tới entity `@SoftDelete` (gặp ở module interview); đơn đã có snapshot nên không cần join.
- `Wallet`, `PaymentOrder` có `@Version`.
- Tiền là `long` (VND, credit) — không `double`, không `BigDecimal` (VNPay chỉ nhận số nguyên).
- `EmployerPost` thêm `private Instant paidUntil;` (`@Column(name = "paid_until")`).

### 1.4 Repository — query cần có
```java
// WalletRepository
Optional<Wallet> findByCompanyId(Long companyId);
@Lock(PESSIMISTIC_WRITE) @Query("select w from Wallet w where w.companyId = :companyId")
Optional<Wallet> findByCompanyIdForUpdate(Long companyId);
@Modifying @Query(value = "INSERT INTO wallets(company_id, free_posts_remaining) VALUES (:companyId, :free) ON CONFLICT (company_id) DO NOTHING", nativeQuery = true)
int insertIfAbsent(Long companyId, int free);

// PaymentOrderRepository
Optional<PaymentOrder> findByCode(String code);
@Lock(PESSIMISTIC_WRITE) @Query("select o from PaymentOrder o where o.code = :code")
Optional<PaymentOrder> findByCodeForUpdate(String code);
long countByCompanyIdAndStatus(Long companyId, PaymentOrderStatus status);
@Query("select o.code from PaymentOrder o where o.status = 'PENDING' and o.createdAt < :before and (o.lastQueriedAt is null or o.lastQueriedAt < :queriedBefore)")
List<String> findReconcileCandidates(Instant before, Instant queriedBefore, Pageable limit);
Page<PaymentOrder> findAll(Specification<PaymentOrder>, Pageable);

// WalletLedgerEntryRepository
Page<WalletLedgerEntry> findByWalletId(Long walletId, Pageable pageable);
@Query("select coalesce(sum(e.amount),0) from WalletLedgerEntry e where e.walletId = :walletId")
long sumAmountByWalletId(Long walletId);
```

### Xong khi
- App khởi động với DB trống (throwaway Postgres 15433) → migration chạy, seed có 3 gói + 3 giá.
- Thử `UPDATE wallet_ledger_entries …` bằng psql → bị trigger chặn.

---

## P2 — Ví & sổ cái (1 ngày)

### `WalletService`
```java
Wallet getOrCreate(Long companyId);                          // insertIfAbsent(companyId, freePostQuota) rồi find
WalletLedgerEntry credit(CreditCommand cmd);                  // TOPUP / REFUND / ADJUST_PLUS
WalletLedgerEntry debit(DebitCommand cmd);                    // SPEND / ADJUST_MINUS — ném WALLET_INSUFFICIENT_BALANCE
WalletLedgerEntry useFreePost(Long companyId, Long postId, String serviceCode); // FREE_USE, amount 0
Page<LedgerEntryResponse> ledger(Long companyId, LedgerFilterRequest filter);
```

Quy tắc bắt buộc:
1. Mọi hàm ghi đều `@Transactional(propagation = MANDATORY)` — người gọi (đơn/tin/admin) mở transaction để ví + ledger + nghiệp vụ commit cùng nhau.
2. Luôn lấy ví bằng `findByCompanyIdForUpdate` trước khi đổi `balance`.
3. Thứ tự khoá cố định để tránh deadlock: **đơn → ví** (IPN) ; **tin → ví** (đăng tin) ; chỉ **ví** (admin). Không luồng nào khoá ví rồi mới khoá đơn/tin.
4. `balance_after` = số dư sau khi đổi; ledger lưu trong cùng transaction.
5. `debit` khi `balance < amount` → `BadRequestException(WALLET_INSUFFICIENT_BALANCE)`; response kèm `required`, `balance` để FE gợi ý nạp.
6. `ADJUST_*` bắt buộc `reason` (≥ 10 ký tự) và `createdByUserId`.

### ErrorMessage mới (thêm vào `ErrorMessage` + `messages-vi/en.properties`)
`WALLET_NOT_FOUND`, `WALLET_INSUFFICIENT_BALANCE`, `WALLET_ADJUST_REASON_REQUIRED`, `WALLET_ADJUST_NEGATIVE_BALANCE`.

### Test — `WalletServiceTest`
- `getOrCreate` gọi 2 lần chỉ tạo 1 ví, ví mới có `free_posts_remaining = 2`.
- `credit` cộng đúng, ledger `balance_after` đúng.
- `debit` đủ tiền → trừ; thiếu tiền → exception, số dư không đổi, không có ledger.
- `ADJUST_MINUS` không có lý do → exception.
- (Integration, chạy với Postgres thật) 2 thread cùng `debit` 60 trên ví 100 → đúng 1 thành công, số dư 40.

---

## P3 — VNPay client (1 ngày)

### `VnPaySigner` (thuần, không phụ thuộc Spring — dễ test)
```java
public static String hashData(Map<String, String> params) {
    return new TreeMap<>(params).entrySet().stream()
            .filter(e -> StringUtils.hasText(e.getValue()))
            .map(e -> enc(e.getKey()) + "=" + enc(e.getValue()))
            .collect(Collectors.joining("&"));
}
public static String hmacSha512(String secret, String data) { /* Mac "HmacSHA512", hex lowercase */ }
public static boolean verify(Map<String, String> params, String secret) {
    // bỏ vnp_SecureHash, vnp_SecureHashType → hashData → so sánh bằng MessageDigest.isEqual (không phân biệt hoa thường)
}
private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.US_ASCII); }
```
Chuỗi đem ký và query string trên URL **dùng cùng một hàm encode** (lỗi phổ biến nhất).

### `VnPayClient implements PaymentGatewayClient`
```java
PaymentGatewayType type();                                    // VNPAY
CreatedPayment createPaymentUrl(GatewayCreateRequest req);    // → {paymentUrl, gatewayCreateDate}
GatewayQueryResult query(PaymentOrder order);                 // QueryDR
GatewayPaymentResult parseCallback(Map<String, String> params); // verify + map tham số → kết quả chuẩn hoá
boolean isConfigured();                                        // tmnCode + hashSecret có giá trị
```

**Tham số tạo URL** (`vnp_Command=pay`):

| Tham số | Giá trị |
|---|---|
| `vnp_Version` | `2.1.0` |
| `vnp_Command` | `pay` |
| `vnp_TmnCode` | config |
| `vnp_Amount` | `order.amountVnd * 100` |
| `vnp_CurrCode` | `VND` |
| `vnp_TxnRef` | `order.code` |
| `vnp_OrderInfo` | `Nap credit SmartHire don <code>` (không dấu, không ký tự đặc biệt) |
| `vnp_OrderType` | `other` |
| `vnp_Locale` | `vn` |
| `vnp_ReturnUrl` | config `return-url` |
| `vnp_IpAddr` | IP client (P0 bước 6) |
| `vnp_CreateDate` | `now` theo `Asia/Ho_Chi_Minh`, `yyyyMMddHHmmss` |
| `vnp_ExpireDate` | `createDate + 15'` |
| `vnp_BankCode` | chỉ gửi nếu FE chọn (`VNBANK`/`VNPAYQR`/`INTCARD`) |
| `vnp_SecureHash` | `hmacSha512(hashSecret, hashData(params))` |

**QueryDR** — `POST {api-url}` JSON:
`vnp_RequestId` (random, unique), `vnp_Version`, `vnp_Command=querydr`, `vnp_TmnCode`, `vnp_TxnRef`, `vnp_OrderInfo`, `vnp_TransactionDate` (= `gateway_create_date`), `vnp_CreateDate` (now), `vnp_IpAddr` (IP server), `vnp_SecureHash`.
Chuỗi ký QueryDR **khác** chuỗi ký pay: các giá trị nối bằng `|` theo thứ tự cố định (`requestId|version|command|tmnCode|txnRef|transactionDate|createDate|ipAddr|orderInfo`). Response cũng có chữ ký riêng → verify trước khi tin. ⚠️ Đối chiếu đúng thứ tự trường với trang tài liệu *querydr* của VNPay khi code.

Dùng `RestClient` với timeout `app.payment.vnpay.timeout`; lỗi mạng → ném `PaymentGatewayException` (job bắt và thử lại lần sau).

### `GatewayPaymentResult` (chuẩn hoá, dùng chung VNPay/MOCK)
```java
record GatewayPaymentResult(String orderCode, boolean signatureValid, boolean success,
        long amountVnd, String gatewayTxnNo, String bankCode, String cardType,
        String responseCode, String transactionStatus, String payDate, String message) {}
```
`success = "00".equals(responseCode) && "00".equals(transactionStatus)`; `amountVnd = vnp_Amount / 100`.

### Test — `VnPaySignerTest`, `VnPayClientTest`
- Ký rồi verify cùng tham số → true; sửa 1 ký tự `vnp_Amount` → false; thiếu `vnp_SecureHash` → false.
- Giá trị có dấu cách/ký tự đặc biệt (`vnp_OrderInfo`) encode giống nhau ở URL và chuỗi ký.
- Thứ tự tham số đầu vào khác nhau → cùng chữ ký.
- `createPaymentUrl`: `vnp_Amount` = giá × 100, `vnp_CreateDate` đúng GMT+7 (cố định `Clock` trong test).
- `query` với `MockRestServiceServer`: thành công / không tìm thấy (`vnp_ResponseCode` ≠ 00) / timeout.

---

## P4 — Đơn thanh toán & API nhà tuyển dụng (1 ngày)

### `PaymentOrderService`
```java
CreatePaymentOrderResponse create(CreatePaymentOrderRequest req, String clientIp);
PaymentOrderResponse get(String code);          // chỉ chủ công ty xem được
Page<PaymentOrderResponse> search(PaymentOrderFilterRequest filter);
PaymentOrderResponse cancel(String code);
```

**`create` — các bước**
1. User hiện tại là `EMPLOYER`, có company, company `VERIFIED` (dùng lại logic của `EmployerPostServiceImpl.getVerifiedCurrentEmployerCompany` — tách sang helper dùng chung nếu cần).
2. Gói `active` và chưa xoá → nếu không: `PAYMENT_PACKAGE_NOT_FOUND` / `PAYMENT_PACKAGE_INACTIVE`.
3. Gateway: mặc định `VNPAY`; `MOCK` chỉ khi `mock.enabled`; cổng chưa cấu hình → `PAYMENT_GATEWAY_UNAVAILABLE`.
4. `countByCompanyIdAndStatus(PENDING) >= maxPendingOrders` → `PAYMENT_TOO_MANY_PENDING_ORDERS`.
5. `wallet = walletService.getOrCreate(companyId)`.
6. Sinh `code` = `SH` + `yyMMddHHmmss` (GMT+7) + 4 ký tự ngẫu nhiên `[A-Z0-9]` → VD `SH261027143005K7QZ` (≤ 32, unique; trùng thì sinh lại).
7. Lưu `PaymentOrder` `PENDING` với snapshot gói (`package_code/name`, `amount_vnd`, `credits`, `bonus_credits`), `expires_at = now + 15'`.
8. Gọi `gatewayClient.createPaymentUrl(...)` → lưu `payment_url`, `gateway_create_date`.
9. Trả `{orderCode, gateway, paymentUrl, amountVnd, credits, bonusCredits, expiresAt}`.

**`cancel`**: khoá đơn `FOR UPDATE`; chỉ `PENDING` → `CANCELLED`, `completed_by = USER_CANCEL`. (Nếu sau đó VNPay vẫn báo thành công qua IPN → xem P5 "đơn đã huỷ nhưng tiền về".)

### Controller

`EmployerPaymentController` — `@RequestMapping("/api/v1/employer/payments")`

| Method | Path | Body / Query | Trả |
|---|---|---|---|
| GET | `/packages` | — | `List<PaymentPackageResponse>` (active, sort) |
| GET | `/service-prices` | `?serviceType=POST_PUBLISH` | `List<ServicePriceResponse>` |
| POST | `/orders` | `{packageId, gateway?, bankCode?}` | `CreatePaymentOrderResponse` |
| POST | `/orders/search` | `{status?, from?, to?, page, size}` | `Page<PaymentOrderResponse>` |
| GET | `/orders/{code}` | — | `PaymentOrderResponse` |
| POST | `/orders/{code}/cancel` | — | `PaymentOrderResponse` |

`EmployerWalletController` — `@RequestMapping("/api/v1/employer/wallet")`

| Method | Path | Trả |
|---|---|---|
| GET | `` | `{balance, freePostsRemaining, pendingOrders}` |
| POST | `/ledger/search` | `Page<LedgerEntryResponse>` (lọc `entryType`, thời gian) |

Theo style hiện có: `ResponseEntity.ok(ApiResponse.success(data, "PAYMENT_ORDER_CREATE_SUCCESS"))`; search dùng `POST …/search` như `AdminPostController`; filter kế thừa `BaseFilter`.

### ErrorMessage mới
`PAYMENT_PACKAGE_NOT_FOUND`, `PAYMENT_PACKAGE_INACTIVE`, `PAYMENT_GATEWAY_UNAVAILABLE`, `PAYMENT_GATEWAY_NOT_SUPPORTED`, `PAYMENT_TOO_MANY_PENDING_ORDERS`, `PAYMENT_ORDER_NOT_FOUND`, `PAYMENT_ORDER_ACCESS_DENIED`, `PAYMENT_ORDER_NOT_PENDING`, `PAYMENT_COMPANY_NOT_VERIFIED`.

### Test — `PaymentOrderServiceTest`
- Tạo đơn: giá/credit lấy từ gói, **bỏ qua** mọi số tiền client gửi; snapshot đúng; `expires_at` đúng.
- Gói inactive / company chưa verified / quá 3 đơn PENDING → lỗi tương ứng.
- Xem đơn của công ty khác → `PAYMENT_ORDER_ACCESS_DENIED`.
- Huỷ đơn `SUCCESS` → `PAYMENT_ORDER_NOT_PENDING`.

---

## P5 — IPN, Return URL, cổng MOCK (1.5 ngày)

### `PaymentResultProcessor` — trái tim của luồng
Dùng chung cho IPN, QueryDR, MOCK. Một `@Transactional`:

```java
public ProcessOutcome apply(GatewayPaymentResult result, PaymentCompletionSource source) {
    PaymentOrder order = orders.findByCodeForUpdate(result.orderCode()).orElse(null);
    if (order == null)                          return ORDER_NOT_FOUND;        // IPN 01
    if (result.amountVnd() != order.getAmountVnd()) return INVALID_AMOUNT;    // IPN 04 (không đổi đơn)
    if (order.getStatus() == SUCCESS)           return ALREADY_CONFIRMED;     // IPN 02
    if (order.getStatus() != PENDING && !result.success()) return ALREADY_CONFIRMED;

    copyGatewayFields(order, result, source);   // txnNo, bankCode, cardType, responseCode, …
    if (result.success()) {
        if (order.getStatus() != PENDING) {     // CANCELLED/EXPIRED nhưng tiền vẫn về
            order.setNote("Paid after " + order.getStatus() + " — credited");
        }
        order.setStatus(SUCCESS); order.setPaidAt(now); order.setFinishedAt(now);
        walletService.credit(TOPUP, order.getCompanyId(), order.getCredits() + order.getBonusCredits(),
                             PAYMENT_ORDER, order.getId(), "Nạp gói " + order.getPackageName());
        events.publishEvent(new PaymentSucceededEvent(order.getId()));
        return CONFIRMED;                       // IPN 00
    }
    order.setStatus(FAILED); order.setFinishedAt(now);
    return CONFIRMED;                           // IPN 00 (đã ghi nhận thất bại)
}
```

Quyết định quan trọng: **đơn đã CANCELLED/EXPIRED mà VNPay báo thành công → vẫn cộng credit** (khách đã bị trừ tiền thật; không cộng là mất tiền của khách). Ghi `note` để admin thấy.

### `VnPayCallbackController`

```java
@Hidden @RestController @RequiredArgsConstructor
public class VnPayCallbackController {

    @GetMapping("/api/v1/webhooks/vnpay/ipn")
    public ResponseEntity<VnPayIpnResponse> ipn(@RequestParam Map<String, String> params) { ... }

    @GetMapping("/api/v1/payments/vnpay/return")
    public ResponseEntity<Void> returnUrl(@RequestParam Map<String, String> params) { ... }
}
```

**IPN**
1. Ghi `payment_gateway_logs` (kind `IPN`, payload = query string) — luôn ghi, kể cả khi lỗi.
2. `result = vnPayClient.parseCallback(params)`; sai chữ ký → `{"RspCode":"97","Message":"Invalid signature"}`.
3. `processor.apply(result, IPN)` → map: `CONFIRMED→00 Confirm Success`, `ALREADY_CONFIRMED→02 Order already confirmed`, `ORDER_NOT_FOUND→01 Order not found`, `INVALID_AMOUNT→04 Invalid amount`.
4. Mọi exception → log + `{"RspCode":"99","Message":"Unknown error"}`.
5. **Không** trả qua `ApiResponse`/`GlobalExceptionHandler` — VNPay cần đúng JSON `{RspCode, Message}`; bắt hết exception trong controller.
6. Cập nhật `result_code` vào log.

**Return URL**
1. Ghi log kind `RETURN`.
2. Verify chữ ký (chỉ để quyết định thông điệp — **không** đổi trạng thái đơn).
3. `302` → `{app.payment.result-url}?code=<vnp_TxnRef>` (thêm `&invalid=1` nếu sai chữ ký).
4. FE trang kết quả gọi `GET /api/v1/employer/payments/orders/{code}` mỗi 2s, tối đa ~30s; còn `PENDING` thì hiển thị "Đang xác nhận, kết quả sẽ cập nhật trong vài phút".

**SecurityConfig** — thêm vào nhóm `HttpMethod.GET` permitAll:
```java
"/api/v1/webhooks/vnpay/ipn",
"/api/v1/payments/vnpay/return",
```

### Cổng MOCK
- `MockPaymentGatewayClient.createPaymentUrl` → `paymentUrl = {FE}/employer/payment/mock?code=<code>`.
- `MockPaymentController` — `POST /api/v1/employer/payments/mock/{code}/complete` body `{success: true|false}`; bean chỉ tạo khi `@ConditionalOnProperty("app.payment.mock.enabled")`; chỉ chủ đơn gọi được; dựng `GatewayPaymentResult` (signatureValid = true, amount = đơn) → `processor.apply(result, MOCK)`.
- Đơn MOCK bị job đối soát bỏ qua phần QueryDR (chỉ xét hết hạn).

### Test — `PaymentResultProcessorTest`, `VnPayCallbackControllerTest`
| Ca | Kỳ vọng |
|---|---|
| IPN thành công lần đầu | đơn `SUCCESS`, ví +credits+bonus, 1 ledger `TOPUP`, RspCode `00`, phát event |
| IPN thành công gửi lại lần 2 | RspCode `02`, ví không đổi, vẫn 1 ledger |
| IPN sai chữ ký | `97`, đơn không đổi, có log `signature_valid=false` |
| IPN sai số tiền | `04`, đơn vẫn `PENDING` |
| IPN mã đơn lạ | `01` |
| IPN `vnp_ResponseCode=24` (khách huỷ) | đơn `FAILED`, ví không đổi, `00` |
| IPN thành công cho đơn đã `CANCELLED` | đơn `SUCCESS`, có `note`, ví được cộng |
| Exception trong DB | `99`, transaction rollback |
| Return URL | luôn 302 về FE, không đổi trạng thái đơn |
| MOCK khi `mock.enabled=false` | 404 |

---

## P6 — Job đối soát (0.5 ngày)

`PaymentReconcileJob` — theo mẫu `InterviewScheduler` (try/catch từng phần, `TransactionTemplate` từng đơn):

```java
@Scheduled(fixedDelayString = "${app.payment.reconcile-interval:5m}",
           initialDelayString = "${app.payment.reconcile-interval:5m}")
public void run() {
    // 1. Đơn VNPAY PENDING tạo > 10' trước, chưa query trong 5' gần nhất, tối đa 50 đơn/lượt
    //    → vnPayClient.query(order)
    //       - VNPay trả giao dịch thành công/thất bại → processor.apply(result, QUERYDR)
    //       - Chưa có giao dịch & now > expires_at + 15' → EXPIRED (completed_by = SYSTEM)
    //       - Lỗi mạng → tăng query_attempts, cập nhật last_queried_at, để lượt sau
    // 2. Đơn MOCK PENDING quá expires_at → EXPIRED
}
```

- Mỗi lần gọi QueryDR ghi `payment_gateway_logs` kind `QUERYDR`.
- Sau 12 lần thất bại liên tiếp (~1 giờ) → `EXPIRED` + `note = "QueryDR unreachable"` (admin vẫn re-query thủ công được ở P8).
- API thủ công cho HR (tuỳ chọn): `POST /api/v1/employer/payments/orders/{code}/sync` — gọi QueryDR ngay cho đơn của mình (rate-limit 1 lần/30s/đơn).

### Test — `PaymentReconcileJobTest`
- Đơn quá hạn, QueryDR báo thành công → `SUCCESS` + cộng ví.
- Đơn quá hạn, QueryDR không thấy → `EXPIRED`.
- QueryDR timeout → đơn vẫn `PENDING`, `query_attempts` tăng.
- Một đơn lỗi không làm dừng các đơn còn lại.

---

## P7 — Thu phí đăng tin (1 ngày)

### Thay đổi `EmployerPostServiceImpl`
- `UpdateEmployerPostStatusRequest` thêm `private String publishPriceCode;` (tuỳ chọn; null → giá `is_default` của `POST_PUBLISH`).
- `updateEmployerPostStatus` khi `status == ACTIVE`: khoá tin `FOR UPDATE` (dùng `employerPostRepository.findForUpdate`) rồi gọi `activate(post, priceCode)`.
- `activate` mới:
  ```java
  ensureCompanyVerified(...); ensureRequiredInformationForActivation(post);
  Instant now = Instant.now();
  if (post.getPaidUntil() == null || !post.getPaidUntil().isAfter(now)) {
      ChargeResult charge = postPublishingChargeService.charge(post, priceCode); // free quota trước, rồi credit
      post.setPaidUntil(now.plus(charge.durationDays(), DAYS));
      post.setActiveDate(now);
  }
  if (post.getExpireDate() == null || post.getExpireDate().isAfter(post.getPaidUntil())
          || !post.getExpireDate().isAfter(now)) {
      post.setExpireDate(post.getPaidUntil());   // hạn nhận hồ sơ không vượt thời gian đã trả
  }
  post.setStatus(PostStatus.ACTIVE);
  ```
- `applyRequest` (sửa tin): nếu tin đang có `paidUntil` mà `request.expireDate > paidUntil` → `EMPLOYER_POST_EXPIRE_DATE_EXCEEDS_PAID_PERIOD`.
- `EmployerPostResponse` thêm `paidUntil`.

### `PostPublishingChargeService`
```java
ChargeResult charge(EmployerPost post, String priceCode) {
    ServicePrice price = catalog.requireActive(POST_PUBLISH, priceCode);   // SERVICE_PRICE_NOT_FOUND / INACTIVE
    Wallet wallet = walletService.getOrCreate(companyId);
    if (wallet.getFreePostsRemaining() > 0) {
        walletService.useFreePost(companyId, post.getId(), price.getCode());   // FREE_USE, amount 0, free_posts_remaining - 1
        return new ChargeResult(price.getDurationDays(), 0, true);
    }
    walletService.debit(SPEND, companyId, price.getCredits(), EMPLOYER_POST, post.getId(),
                        "Đăng tin " + price.getDurationDays() + " ngày: " + post.getTitle());
    return new ChargeResult(price.getDurationDays(), price.getCredits(), false);
}
```
> Lượt miễn phí áp dụng cho mọi gói thời hạn? → **Chỉ áp dụng cho gói mặc định 30 ngày**; chọn gói khác thì trừ credit. (Tránh "miễn phí 60 ngày".)

### API báo giá cho FE (hộp xác nhận trước khi đăng)
`GET /api/v1/employer/posts/{id}/publish-quote` →
```json
{
  "needsPayment": true,
  "paidUntil": null,
  "freePostsRemaining": 0,
  "balance": 40,
  "options": [
    {"code":"POST_PUBLISH_15D","durationDays":15,"credits":30,"affordable":true},
    {"code":"POST_PUBLISH_30D","durationDays":30,"credits":50,"affordable":false,"isDefault":true},
    {"code":"POST_PUBLISH_60D","durationDays":60,"credits":90,"affordable":false}
  ]
}
```

### ErrorMessage mới
`SERVICE_PRICE_NOT_FOUND`, `SERVICE_PRICE_INACTIVE`, `EMPLOYER_POST_EXPIRE_DATE_EXCEEDS_PAID_PERIOD` (+ dùng lại `WALLET_INSUFFICIENT_BALANCE`).

### Test — bổ sung `EmployerPostServiceTest`
- Lần đầu đăng, còn lượt miễn phí → không trừ credit, `free_posts_remaining` giảm, ledger `FREE_USE`.
- Hết lượt miễn phí, đủ credit → trừ đúng giá, `paidUntil = now + 30d`, `expireDate ≤ paidUntil`.
- Không đủ credit → `WALLET_INSUFFICIENT_BALANCE`, tin vẫn `DRAFT`, ví không đổi.
- `ACTIVE → CLOSED → ACTIVE` khi còn hạn → **không** trừ lần 2.
- Hết `paidUntil` rồi active lại → trừ lần mới (gia hạn).
- Gửi 2 request active đồng thời → chỉ trừ 1 lần (nhờ khoá tin).
- Tin cũ (backfill `paid_until`) active lại trong hạn → không trừ.

---

## P8 — Admin (1.5 ngày)

### Quyền — `PaymentPermission implements AppPermission`
| Enum | value | Dùng cho |
|---|---|---|
| `PAYMENT_ADMIN_READ` | `payment_admin_read` | xem đơn, ví, ledger, thống kê, log cổng |
| `PAYMENT_ADMIN_CATALOG_MANAGE` | `payment_admin_catalog_manage` | CRUD gói, bảng giá |
| `PAYMENT_ADMIN_WALLET_ADJUST` | `payment_admin_wallet_adjust` | cộng/trừ credit thủ công, re-query đơn |

- Thêm `Arrays.stream(PaymentPermission.values())` vào `PermissionSeedingJob.getAllPermissions()`.
- Changelog admin `db/changelog/admin/0005-admin-payment-permissions.yaml` (cùng mẫu `0001-admin-permissions.yaml`) + include vào `db.changelog-admin.yaml`.

### Endpoint (`/api/v1/admin/...`, controller gắn `@PreAuthorize("hasAuthority('payment_admin_read')")`, ghi dùng `access.beginMutation(...)` như `CompanyServiceImpl`)

| Method | Path | Mô tả |
|---|---|---|
| POST | `/payment-packages/search` | danh sách gói (kể cả inactive) |
| POST | `/payment-packages` | tạo gói |
| PUT | `/payment-packages/{id}` | sửa (đơn cũ không bị ảnh hưởng nhờ snapshot) |
| PATCH | `/payment-packages/{id}/active` | bật/tắt |
| DELETE | `/payment-packages/{id}` | soft delete |
| *(tương tự)* | `/service-prices…` | bảng giá; đảm bảo mỗi `service_type` có đúng 1 `is_default` |
| POST | `/payment-orders/search` | lọc `status, gateway, companyId, code, from, to` |
| GET | `/payment-orders/{code}` | chi tiết + danh sách `payment_gateway_logs` của đơn |
| POST | `/payment-orders/{code}/requery` | gọi QueryDR ngay |
| POST | `/wallets/search` | ví theo công ty (tên công ty, số dư, lượt miễn phí) |
| POST | `/wallets/{companyId}/ledger/search` | sổ cái 1 công ty |
| POST | `/wallets/{companyId}/adjust` | `{amount: ±n, reason}` → `ADJUST_PLUS/MINUS` |
| GET | `/wallets/reconciliation` | ví nào có `balance ≠ SUM(ledger)` (kỳ vọng rỗng) |
| GET | `/payment-stats` | `?from&to&groupBy=DAY|MONTH|PACKAGE` |

**Audit**: mọi thao tác ghi gọi `adminAuditService.record(actor, action, type, id, before, after)` — action: `PAYMENT_PACKAGE_CREATE/UPDATE/DELETE`, `SERVICE_PRICE_*`, `WALLET_ADJUST`, `PAYMENT_ORDER_REQUERY`.

**Thống kê** (`PaymentStatsService`, native SQL):
```sql
SELECT date_trunc(:unit, paid_at AT TIME ZONE 'Asia/Ho_Chi_Minh') AS bucket,
       COUNT(*) AS orders, SUM(amount_vnd) AS revenue, SUM(credits + bonus_credits) AS credits_issued
FROM payment_orders WHERE status = 'SUCCESS' AND paid_at BETWEEN :from AND :to
GROUP BY bucket ORDER BY bucket;
```
Kèm tổng: số đơn theo trạng thái, tỉ lệ thành công, tổng credit đã tiêu (`SUM(-amount) WHERE entry_type='SPEND'`), tổng số dư đang lưu hành (`SUM(balance)`).

### Test
- Người không có quyền → 403; có quyền → OK; mỗi thao tác ghi có 1 bản ghi audit.
- Điều chỉnh âm vượt số dư → `WALLET_ADJUST_NEGATIVE_BALANCE`.
- Đặt `is_default` cho giá mới → giá cũ tự bỏ `is_default` (trong 1 transaction).
- `reconciliation` trả rỗng sau toàn bộ test luồng.

---

## P9 — Email, tài liệu FE, E2E, demo (1 ngày)

### Email
- `EmailTemplateCode.PAYMENT_SUCCESS` (tiêu đề VI/EN + HTML cùng style các template hiện có), biến: `companyName`, `orderCode`, `packageName`, `amount`, `credits`, `balance`, `paidAt`, `walletUrl`.
- `PaymentEmailListener` — `@TransactionalEventListener` trên `PaymentSucceededEvent` (giống `InterviewEmailListener`), gửi tới email chủ công ty; lỗi gửi mail chỉ log, không ảnh hưởng đơn.
- (Tuỳ chọn) `WALLET_LOW_BALANCE` khi số dư sau trừ < giá đăng tin mặc định.

### Tài liệu & công cụ
- `docs/payment-api.md` cho FE (cùng format `interview-api.md`): endpoint, request/response mẫu, mã lỗi, **luồng màn hình**:
  1. Trang *Ví & gói credit*: số dư, lượt miễn phí, các gói (badge "Khuyên dùng"), nút Mua.
  2. Mua → `POST /orders` → `window.location = paymentUrl`.
  3. Trang `/employer/payment/result?code=` → poll đơn → Thành công / Thất bại / Đang xác nhận.
  4. Trang *Lịch sử*: tab Đơn thanh toán, tab Biến động credit.
  5. Hộp xác nhận khi bấm "Đăng tin": gọi `publish-quote`, chọn thời hạn, nếu thiếu credit → nút "Nạp thêm".
  6. Trang MOCK `/employer/payment/mock?code=` (2 nút Thành công/Thất bại) — chỉ hiện khi đơn có `gateway = MOCK`.
  7. Admin: Gói, Bảng giá, Đơn thanh toán (+ log cổng), Ví công ty (+ điều chỉnh), Thống kê doanh thu.
- Postman: thêm folder `Payment` vào `postman/smart-job-api.postman_collection.json` (employer + admin + một request IPN mẫu có chữ ký sinh bằng pre-request script).
- Cập nhật `.env.example`, `README.md` (mục cấu hình VNPay).

### E2E local (theo cách chạy throwaway Postgres 15433)
1. Chạy app với `PAYMENT_MOCK_ENABLED=true`, seed employer mock (`tools/seed_mock_employer.sql`).
2. Đăng 2 tin → miễn phí; tin thứ 3 → lỗi thiếu credit.
3. Mua gói STANDARD qua MOCK → ví 550 → đăng tin thứ 3 → ví 500.
4. Gọi IPN giả (chữ ký sinh bằng `VnPaySigner` từ test util) 2 lần → lần 2 trả `02`.
5. `GET /admin/wallets/reconciliation` → rỗng.

### E2E sandbox (trên server deploy, IPN URL đã đăng ký)
1. Mua gói → trang VNPay → chọn **NCB** → thẻ test → OTP → về trang kết quả → `SUCCESS` ≤ vài giây.
2. Bấm **Huỷ** trên VNPay → đơn `FAILED` (mã 24).
3. Mở trang thanh toán rồi đóng tab, chờ > 15' → job đối soát chuyển `EXPIRED`.
4. Admin xem log IPN của đơn, re-query, thống kê doanh thu ngày hôm nay.

### Kịch bản demo bảo vệ (~5 phút)
1. HR đăng tin miễn phí → hết lượt → bị chặn, hiện gợi ý nạp.
2. Mua gói qua VNPay sandbox (thẻ NCB) → số dư tăng → đăng tin thành công.
3. Mở admin: đơn vừa trả, log IPN thô (chữ ký, mã 00), sổ cái công ty, thống kê.
4. Giải thích 3 chốt an toàn: verify chữ ký · IPN lặp không cộng 2 lần (cho xem log 2 IPN, 1 ledger) · đối soát QueryDR.
5. Dự phòng: sandbox chậm/lỗi → chuyển cổng MOCK.

---

## GĐ2 — Tin nổi bật & mở rộng

| # | Việc | Chi tiết chính |
|---|---|---|
| G1 | **Tin nổi bật** | `employer_posts.featured_until`; seed `POST_FEATURED_7D` 70 · `POST_FEATURED_14D` 120 credit; `POST /api/v1/employer/posts/{id}/feature {priceCode}` → khoá tin, trừ credit, `featured_until = max(now, featured_until) + N ngày`; chỉ tin `ACTIVE` còn hạn; `PublicPostFilterRequest.sort()` → `featured_until > now` lên đầu (CASE/expression sort trong Specification), response thêm `featured`; `@CacheEvict` `PUBLIC_POST_SEARCH`. Index `(featured_until)` |
| G2 | Hoàn credit khi admin từ chối tin | Lắng nghe sự kiện moderation `REJECTED` trong 24h kể từ `activeDate` → ledger `REFUND` theo ledger `SPEND` gốc (unique theo `ref_id` gốc) |
| G3 | Job kiểm tra bảo toàn | Job đêm chạy query của `/wallets/reconciliation`, lệch → email admin |
| G4 | Quota AI screening / phút phỏng vấn VideoSDK | Thêm `service_type` `AI_SCREENING`, `INTERVIEW_MINUTE`; trừ credit tại điểm gọi dịch vụ |
| G5 | Biên nhận PDF | `openhtmltopdf`, đính kèm email `PAYMENT_SUCCESS` |
| G6 | Cổng thứ 2 (PayOS/MoMo) | Thêm 1 class `PaymentGatewayClient` + 1 webhook controller; `PaymentResultProcessor` dùng lại nguyên |

---

## 13. Kịch bản kiểm thử tổng

| Nhóm | Ca | Bước |
|---|---|---|
| Ký | đúng/sai/thiếu chữ ký, encode ký tự đặc biệt | P3 |
| Tạo đơn | giá từ server, snapshot, giới hạn PENDING, company chưa verify | P4 |
| IPN | 00 / 01 / 02 / 04 / 97 / 99, IPN lặp, IPN cho đơn đã huỷ | P5 |
| Return | luôn redirect, không đổi trạng thái | P5 |
| Đối soát | QueryDR thành công / không thấy / timeout, EXPIRED | P6 |
| Ví | cộng/trừ/thiếu tiền/đồng thời, ledger append-only (trigger) | P2, P1 |
| Đăng tin | miễn phí, trả phí, thiếu credit, mở lại trong hạn, gia hạn, double-click | P7 |
| Admin | quyền, audit, điều chỉnh, default price, reconciliation rỗng | P8 |
| Startup | app khởi động sạch với migration mới (bắt lỗi mapping Hibernate mà unit test không bắt) | mọi bước có entity |

Lệnh build/test (Maven offline):
```bash
~/.m2/wrapper/dists/apache-maven-3.9.11/*/bin/mvn -o test
```

---

## 14. Rủi ro & cách xử lý

| Rủi ro | Ảnh hưởng | Xử lý |
|---|---|---|
| Sandbox VNPay chậm/lỗi đúng hôm bảo vệ | Không demo được | Cổng MOCK bật bằng 1 biến env; quay video demo sandbox trước |
| IPN không tới (URL chưa đăng ký, server sau NAT) | Đơn kẹt PENDING | Job QueryDR + nút "Kiểm tra lại"; log cổng để chứng minh |
| Sai chữ ký do encode | VNPay báo "Sai chữ ký" | Unit test vector cố định; dùng chung 1 hàm encode |
| Lệch giờ (UTC vs GMT+7) | Đơn hết hạn ngay / QueryDR không thấy | Luôn `ZoneId.of("Asia/Ho_Chi_Minh")`, inject `Clock` để test |
| Trừ credit 2 lần | Mất tiền khách | Khoá tin + khoá ví + unique index TOPUP |
| Số dư âm | Sai số liệu | Điều kiện trong service + `CHECK (balance >= 0)` |
| Sửa/xoá ledger | Mất vết | Trigger chặn UPDATE/DELETE |
| Lộ `HashSecret` | Giả mạo IPN | Chỉ để trong `.env`, không log, không trả về API |
| Hibernate soft-delete + LAZY | App không khởi động | Không dùng to-one tới entity soft-delete; chạy app thật sau mỗi bước có entity |

---

## 15. Checklist hoàn thành GĐ1

- [ ] P0 — Có credential sandbox, IPN URL đã gửi VNPay, `.env.example` + `application.yml` cập nhật
- [ ] P1 — Migration `0034`, `0035` chạy sạch; seed 3 gói + 3 giá; trigger append-only hoạt động
- [ ] P2 — `WalletService` + test (kể cả trừ đồng thời)
- [ ] P3 — `VnPaySigner`/`VnPayClient` + test ký, tạo URL, QueryDR
- [ ] P4 — API gói/đơn/ví cho HR + test
- [ ] P5 — IPN đủ 6 mã, Return URL, MOCK, log cổng + test
- [ ] P6 — `PaymentReconcileJob` + test
- [ ] P7 — Thu phí khi active tin, lượt miễn phí, `paid_until`, `publish-quote` + test
- [ ] P8 — Admin 14 endpoint, quyền, audit, thống kê, reconciliation + test
- [ ] P9 — Email `PAYMENT_SUCCESS`, `payment-api.md`, Postman, E2E local + sandbox, kịch bản demo
- [ ] Toàn bộ `mvn test` xanh; app khởi động với DB trống và DB có dữ liệu cũ
