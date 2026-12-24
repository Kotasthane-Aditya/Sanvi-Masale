# Project status — Sanvi Masale

Date: 2026-12-24. This compares the code with the two build prompts and records the state of the client demo.

## Summary

- **Phase 1 prompt (foundation only): complete.** Docker images have never been built or run, and nothing is committed to Git yet.
- **Full platform prompt (18 phases): partly built.** A customer can order with cash on delivery and staff can fulfil the order. It is a demo, not a production system.
- Payment gateway and delivery partner APIs are deliberately not integrated.

## Phase 1 prompt

| Item | Status |
|------|--------|
| Monorepo and three independent Next.js portals | Done |
| Spring Boot (Java 21) API, PostgreSQL, Flyway | Done |
| Swagger / OpenAPI, health endpoint | Done |
| Environment variables, `.gitignore`, Git initialised | Done (no commit yet) |
| Docker Compose | Configuration only; images not built or run |
| Documentation | Done; some older files describe earlier states |

## Full platform prompt

| Area | Status | What is missing |
|------|--------|-----------------|
| Requirements, architecture, ERD | Drafted | Client sign-off |
| Sign-in and roles | Working | OTP, forgot password, token refresh in the portals |
| Products and categories | Working, with photo upload | Bulk import, reviews |
| Storefront | Working: browse, search, product page | Customer profile editing, wishlist |
| Cart and checkout | Working, cash on delivery only | Coupons, GST invoice |
| Online payments | Not integrated (by request) | Gateway, webhooks, refunds. The `V9` payment tables exist but no code uses them |
| Order management | Demo level: confirm, cancel, history | Edits, invoices, notifications |
| Inventory | Demo level: receive, count, reserve on order | Batches, expiry dates, multiple warehouses |
| Manufacturing | Not started | Raw materials, production batches, quality checks |
| Warehouse | Demo level: pick, pack, dispatch, deliver, packing slip | Barcode scanning, staff assignment |
| Delivery partners | Not integrated (by request) | Courier name and tracking number are typed by hand |
| Returns, refunds, support | Not started | All of it |
| Analytics | Dashboard and sales analysis: any date range, day to year grouping, comparisons, products, customers, timing, cities, stock outlook, CSV and print | Profit and margin (no cost prices are stored), forecasting, scheduled email reports |
| Notifications (email, SMS, WhatsApp) | Not started | All of it |
| Testing and security | 47 backend tests | Frontend tests, security review, load test |
| Deployment and CI/CD | Compose file only | Image build check, pipeline, hosting, backups |

## Faults found and fixed during the demo work

| Fault | Effect |
|-------|--------|
| The API rejected the `Idempotency-Key` header from browsers | No order could be placed from the shop |
| Two simultaneous first "Add to cart" requests | Server error |
| Cash on delivery disabled unless configured | Checkout had no payment method |
| No stock control | Unlimited overselling |
| Server-side catalogue requests used the browser's API address | Would fail inside Docker |

## Known issues still open

- Sign-in tokens are kept in `localStorage`. `AUTH-SECURITY.md` asks for memory only; change this before going live.
- Backend tests write into whatever database `DB_URL` names. The `veda` database already holds test records. Point tests at a separate database.
- An unsupported HTTP method returns 500 instead of 405.
- The three portals each carry their own copy of the shared code.
- The demo is configured for `localhost`, so it cannot be opened from a phone or another computer.

## Sample values the client must confirm

The product posters give names and pack sizes but no commercial data. These are placeholders:

- MRP and selling price of every pack
- Opening stock (50 of each pack)
- GST rate (5%) and HSN codes
- Delivery charge (₹49) and free-delivery threshold (₹499)

Demo mode also writes about two years of **invented** sales history (order numbers starting `SAMPLE-`, about 180 sample customers) so the sales analysis has data. The analysis screen says when a report includes it. Never present it as real sales.

Also ask the client for a labelled pack photo of **Yesur Masala**; the poster shows an unlabelled pouch.
