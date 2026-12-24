# Payment Gateway Service

Dual-provider payment backend built with **Spring Boot 3**, **PostgreSQL**, **Stripe Checkout** (international payments), and **Razorpay Orders** (domestic INR payments).

## Key Features
- **Dual-Provider Routing**: Automatically routes `INR` orders to Razorpay Orders and international currencies (`USD`, `EUR`, etc.) to Stripe Checkout Sessions.
- **9 REST Endpoints**: Full order, payment checkout, callback verification, webhook ingestion, and audit query APIs.
- **Server-Side Signature Verification**: Constant-time HMAC-SHA256 verification for `Stripe-Signature` (with timestamp replay tolerance) and `X-Razorpay-Signature` / callback signatures.
- **Webhook Idempotency**: Enforced at the database level via `UNIQUE (provider, event_id)` on `webhook_events`, making duplicate deliveries safe.
- **Payment Lifecycle**: Enforces `CREATED → PENDING → PAID / FAILED` across `orders`, `payments`, and `webhook_events` with stored raw payloads for audit and debugging.

## REST Endpoints (9)

| Method | Path | Description |
| --- | --- | --- |
| `POST` | `/api/v1/orders` | Create a new order (`CREATED`) |
| `GET` | `/api/v1/orders/{orderId}` | Get order details and associated payments |
| `GET` | `/api/v1/orders` | List orders (optional `?status=` filter, paginated) |
| `POST` | `/api/v1/payments/checkout` | Initiate checkout (`PENDING`) via Stripe or Razorpay |
| `GET` | `/api/v1/payments/{paymentId}` | Get payment details and status |
| `POST` | `/api/v1/payments/razorpay/verify` | Verify Razorpay client-side callback signature |
| `POST` | `/api/v1/webhooks/stripe` | Receive and verify Stripe webhooks |
| `POST` | `/api/v1/webhooks/razorpay` | Receive and verify Razorpay webhooks |
| `GET` | `/api/v1/webhooks/events` | Inspect stored webhook events for audit/debugging |

## Local Setup

1. Start PostgreSQL:
   ```bash
   docker compose up -d
   ```
2. Configure environment variables (see `.env.example`).
3. Run tests:
   ```bash
   mvn test
   ```
4. Start the service:
   ```bash
   mvn spring-boot:run
   ```
