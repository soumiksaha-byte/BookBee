# 🐝 BookBee — Microservices E-commerce Platform for Books

BookBee is a **Spring Boot microservices-based e-commerce backend** for buying and selling books.
It supports the complete seller/buyer lifecycle: seller signup and admin verification, book listings,
browsing, checkout with **Stripe** payments, and buyer reviews.

> **Status:** backend complete (7 services). Frontend can be built on top of the API gateway.

---

## Architecture

```
                         ┌──────────────────┐
        Browser ───────▶ │   API Gateway    │ :8080
        (frontend)       │ Spring Cloud GW  │
                         └────────┬─────────┘
                                  │  service discovery (Eureka)
        ┌────────────┬────────────┼─────────────┬──────────────┬────────────┐
        ▼            ▼            ▼             ▼              ▼            ▼
  ┌───────────┐ ┌───────────┐ ┌──────────┐ ┌───────────┐ ┌───────────┐ ┌────────────┐
  │   Auth    │ │  Catalog  │ │  Order   │ │  Payment  │ │  Review   │ │ Discovery  │
  │  :8081    │ │  :8082    │ │  :8083   │ │  :8084    │ │  :8085    │ │  :8761     │
  └─────┬─────┘ └─────┬─────┘ └────┬─────┘ └─────┬─────┘ └─────┬─────┘ └────────────┘
        │             │            │             │             │
        ▼             ▼            ▼             ▼             ▼
   bookbee_auth  bookbee_catalog bookbee_order bookbee_payment bookbee_review
        └─────────────┴────────────┴──────┬──────┴─────────────┘
                                          ▼
                                    MySQL 8 (:3306)
```

**Inter-service communication**

| Path | Mechanism |
|---|---|
| Client → services | HTTP through the API gateway (JWT Bearer tokens) |
| order → catalog | OpenFeign (`/api/books/internal/**`, stock reserve/release) |
| order → payment | OpenFeign (`/api/payments/internal/**`, payment intents) |
| payment → order | OpenFeign (`/api/orders/internal/**`, paid / payment-failed) |
| review → order | OpenFeign (`/api/orders/internal/purchased`) |

Internal endpoints are protected by a shared **`X-Internal-Key`** header (not by user JWTs).
Every service validates user JWTs itself (HS256, shared secret) — the gateway only routes.

## Services

| Service | Port | Database | Responsibility |
|---|---|---|---|
| `discovery-server` | 8761 | – | Netflix Eureka service registry |
| `api-gateway` | 8080 | – | Single entry point, routing, CORS |
| `auth-service` | 8081 | `bookbee_auth` | Signup/login (buyers, sellers), JWT issuing, **admin seller verification** |
| `catalog-service` | 8082 | `bookbee_catalog` | Public book browsing/search, seller book CRUD, stock reservation |
| `order-service` | 8083 | `bookbee_order` | Checkout, order lifecycle, seller/admin order views |
| `payment-service` | 8084 | `bookbee_payment` | Stripe Payment Intents (or mock mode), webhooks, payment status |
| `review-service` | 8085 | `bookbee_review` | Book reviews & ratings (purchase-verified) |

## Functionalities → where they live

1. **Seller applies for approval by signup** → `POST /api/auth/signup` with `role=SELLER` (account starts `PENDING`).
2. **Admin verifies the seller from signup details** → `GET/POST /api/admin/sellers…` (list pending sellers, approve/reject with a reason).
3. **Approved seller lists books** → `POST/PUT/DELETE /api/seller/books` (JWT role `SELLER` + `APPROVED` status required to log in).
4. **Buyer browses books and pays with Stripe** → public `GET /api/books…`, checkout `POST /api/orders`, confirm payment via `POST /api/payments/{id}/confirm` (Stripe test card or built-in mock mode).
5. **Buyer reviews books** → `POST /api/reviews` (only for books the buyer has actually purchased), public read at `GET /api/reviews/book/{id}`.

---

## Tech stack

- Java 17, Spring Boot **3.3.5**, Spring Cloud **2023.0.3** (Eureka, Gateway, OpenFeign, LoadBalancer)
- Spring Security + JWT (OAuth2 Resource Server validation, HS256)
- Spring Data JPA + MySQL 8 (one database per service)
- Stripe Payment Intents (REST) with automatic **mock mode** when no key is configured
- Maven multi-module build, Docker & Docker Compose

---

## Quick start

### Option A — Docker Compose (everything)

```bash
docker compose up --build
```

- Gateway: `http://localhost:8080`
- Eureka dashboard: `http://localhost:8761`
- MySQL: `localhost:3306` (root / `bookbee`)

### Option B — Run locally (recommended for development)

Prerequisites: **JDK 17+**, **Maven 3.9+**, **MySQL 8** running on `localhost:3306`
(root password `bookbee`, or set `DB_USER`/`DB_PASSWORD`). Databases are created automatically.

```bash
# 1. build everything
mvn clean package -DskipTests

# 2. start in this order (each in its own terminal, or use background jobs)
mvn -pl discovery-server spring-boot:run
mvn -pl auth-service     spring-boot:run
mvn -pl catalog-service  spring-boot:run
mvn -pl order-service    spring-boot:run
mvn -pl payment-service  spring-boot:run
mvn -pl review-service   spring-boot:run
mvn -pl api-gateway      spring-boot:run
```

> All traffic (and all curl examples below) goes through **`http://localhost:8080`**.

### Default admin account

Seeded automatically by `auth-service` on first start:

| Field | Value |
|---|---|
| Email | `admin@bookbee.com` |
| Password | `admin123` |

Override with `ADMIN_EMAIL` / `ADMIN_PASSWORD` env vars.

### Configuration

Every setting has a sensible default; override via environment variables (see `.env.example`):

| Variable | Default | Purpose |
|---|---|---|
| `DB_HOST`, `DB_PORT`, `DB_USER`, `DB_PASSWORD` | `localhost`,`3306`,`root`,`bookbee` | MySQL connection |
| `EUREKA_URL` | `http://localhost:8761/eureka/` | Service registry |
| `JWT_SECRET` | built-in base64 secret | HS256 signing/validation key (base64, ≥32 bytes) |
| `INTERNAL_KEY` | built-in base64 key | Shared key for service-to-service calls |
| `STRIPE_SECRET_KEY` | *(empty)* | **Empty ⇒ mock payment mode** |
| `STRIPE_WEBHOOK_SECRET` | *(empty)* | Stripe webhook signature verification |

---

## API reference (via `http://localhost:8080`)

### 1. Auth & seller verification (auth-service)

```bash
# Buyer signup (immediately active, returns a token)
curl -s -X POST localhost:8080/api/auth/signup -H 'Content-Type: application/json' \
  -d '{"name":"Asha Buyer","email":"asha@example.com","password":"secret1","role":"BUYER"}'

# Seller signup (returns "awaiting admin approval", no token yet)
curl -s -X POST localhost:8080/api/auth/signup -H 'Content-Type: application/json' \
  -d '{"name":"Ravi Seller","email":"ravi@example.com","password":"secret1","role":"SELLER",
       "shopName":"Ravi Reads","phone":"+91-9876543210"}'

# Login (buyers/admins; approved sellers only)
curl -s -X POST localhost:8080/api/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"asha@example.com","password":"secret1"}'

# Who am I
curl -s localhost:8080/api/auth/me -H "Authorization: Bearer $TOKEN"
```

Admin verifies sellers:

```bash
ADMIN_TOKEN=$(curl -s -X POST localhost:8080/api/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"admin@bookbee.com","password":"admin123"}' | jq -r .accessToken)

# List sellers awaiting approval
curl -s "localhost:8080/api/admin/sellers?status=PENDING" -H "Authorization: Bearer $ADMIN_TOKEN"

# Approve or reject (with reason)
curl -s -X POST localhost:8080/api/admin/sellers/2/approve -H "Authorization: Bearer $ADMIN_TOKEN"
curl -s -X POST localhost:8080/api/admin/sellers/2/reject  -H "Authorization: Bearer $ADMIN_TOKEN" \
  -H 'Content-Type: application/json' -d '{"reason":"Documents incomplete"}'
```

### 2. Catalog & listings (catalog-service)

```bash
# Public browse: search, category filter, pagination, sorting
curl -s "localhost:8080/api/books?search=harry&page=0&size=20&sort=price,asc"
curl -s  localhost:8080/api/books/1
curl -s  localhost:8080/api/books/categories

# Seller (after approval) manages listings
curl -s -X POST localhost:8080/api/seller/books -H "Authorization: Bearer $SELLER_TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"title":"The Hobbit","author":"J.R.R. Tolkien","isbn":"9780261103344",
       "description":"A classic fantasy adventure.","price":12.99,"currency":"usd",
       "stockQuantity":25,"category":"Fantasy","imageUrl":"https://example.com/hobbit.jpg"}'

curl -s localhost:8080/api/seller/books -H "Authorization: Bearer $SELLER_TOKEN"   # my books
curl -s -X PUT localhost:8080/api/seller/books/1 -H "Authorization: Bearer $SELLER_TOKEN" \
  -H 'Content-Type: application/json' -d '{ ...updated fields... }'
curl -s -X DELETE localhost:8080/api/seller/books/1 -H "Authorization: Bearer $SELLER_TOKEN"
```

### 3. Checkout & Stripe payment (order + payment services)

```bash
# Place an order -> reserves stock, creates a Stripe PaymentIntent (or mock intent)
curl -s -X POST localhost:8080/api/orders -H "Authorization: Bearer $BUYER_TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"items":[{"bookId":1,"quantity":2}],"shippingAddress":"221B Kolkata, IN"}'
# Response includes: orderNumber, totalAmount, paymentId, paymentClientSecret

# Is Stripe configured?  {"mock": true|false}
curl -s localhost:8080/api/payments/config -H "Authorization: Bearer $BUYER_TOKEN"

# MOCK mode: confirm directly (pass "pm_card_decline" to simulate a declined card)
curl -s -X POST localhost:8080/api/payments/1/confirm -H "Authorization: Bearer $BUYER_TOKEN" \
  -H 'Content-Type: application/json' -d '{"paymentMethodId":"pm_card_visa"}'

# REAL Stripe mode: create a PaymentMethod with Stripe.js, then confirm server-side:
#   const pm = await stripe.createPaymentMethod({card});
#   POST /api/payments/{id}/confirm  {"paymentMethodId": pm.id}
# Or confirm client-side with the clientSecret, then verify:
curl -s -X POST localhost:8080/api/payments/1/verify -H "Authorization: Bearer $BUYER_TOKEN"

# Order state
curl -s localhost:8080/api/orders/my   -H "Authorization: Bearer $BUYER_TOKEN"
curl -s localhost:8080/api/orders/1    -H "Authorization: Bearer $BUYER_TOKEN"
curl -s -X PUT localhost:8080/api/orders/1/cancel -H "Authorization: Bearer $BUYER_TOKEN"  # unpaid only
```

**Order lifecycle:** `PENDING → CONFIRMED → SHIPPED → DELIVERED` (or `CANCELLED`).
Payment success flips `PENDING → CONFIRMED` and notifies order-service; failure/cancel releases reserved stock.

**Stripe test mode:** set `STRIPE_SECRET_KEY=sk_test_…`, use card `4242 4242 4242 4242`,
any future expiry, any CVC. Webhook (optional): `stripe listen --forward-to localhost:8080/api/payments/webhook`
with `STRIPE_WEBHOOK_SECRET=whsec_…`. Without keys the payment-service logs
`running in MOCK mode` and everything still works end-to-end.

### 4. Reviews (review-service)

```bash
# Public reads
curl -s "localhost:8080/api/reviews/book/1?page=0&size=10"
curl -s  localhost:8080/api/reviews/book/1/summary      # {"averageRating":4.5,"totalReviews":2}

# Buyer (must have purchased the book) — one review per book, update via PUT
curl -s -X POST localhost:8080/api/reviews -H "Authorization: Bearer $BUYER_TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"bookId":1,"rating":5,"comment":"Loved it!"}'
```

### 5. Admin operations

```bash
curl -s "localhost:8080/api/orders?status=PENDING" -H "Authorization: Bearer $ADMIN_TOKEN"
curl -s -X PUT "localhost:8080/api/orders/1/status?status=SHIPPED" -H "Authorization: Bearer $ADMIN_TOKEN"
curl -s -X PUT "localhost:8080/api/orders/1/status?status=CANCELLED" -H "Authorization: Bearer $ADMIN_TOKEN"
```

### Seller view

```bash
# Orders containing this seller's books (only their line items + their subtotal)
curl -s localhost:8080/api/seller/orders -H "Authorization: Bearer $SELLER_TOKEN"
```

---

## Project layout

```
BookBee/
├── pom.xml                 # parent POM (module list + dependency management)
├── docker-compose.yml      # MySQL + all 7 services
├── Dockerfile              # generic builder: --build-arg MODULE=<service>
├── .env.example
├── discovery-server/       # Eureka
├── api-gateway/            # Spring Cloud Gateway
├── auth-service/           # users, roles, JWT, seller approval
├── catalog-service/        # books, search, stock
├── order-service/          # checkout, order state machine
├── payment-service/        # Stripe (REST) + mock gateway + webhook
└── review-service/         # reviews, ratings, purchase verification
```

Each service is an independent Maven module with its own `application.yml`, database and
REST API; shared conventions (error shape `{"status","message","timestamp"}`, JWT claims
`sub/email/name/role/status`, internal key header) are kept identical across services.

## Error format

```json
{ "status": 409, "message": "Insufficient stock for book 'The Hobbit'", "timestamp": "2026-11-30T12:00:00" }
```

## Roadmap (next steps)

- Frontend (React/Next.js) against the gateway
- Order invoices, refunds, shipping integration
- Async events (Kafka) between order/payment/catalog
- Rate limiting & refresh tokens at the gateway
- Test suites (unit + Testcontainers)

## License

MIT
