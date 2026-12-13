# Feature 12: Integrated Checkout & Invoicing Workflow

Secure payment processing gateway, cart validation, dynamic promotion & reward points discounts, PostgreSQL persistence (`enrollments`, `payments`, `invoices`, `funnel_events`), and downloadable PDF invoices.

## Run Locally

### 1. Backend (`feature12-checkout-invoicing/backend-main`)
- **Supabase Cloud**:
  ```powershell
  cd feature12-checkout-invoicing/backend-main
  $env:DB_PASSWORD="YOUR_SUPABASE_DB_PASSWORD"
  .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=supabase"
  ```
- **Local PostgreSQL** (`edumarket` database):
  ```powershell
  cd feature12-checkout-invoicing/backend-main
  .\mvnw.cmd spring-boot:run
  ```

### 2. Frontend (`feature12-checkout-invoicing/frontend`)
```powershell
cd feature12-checkout-invoicing/frontend
npm install
npm run dev
```
Open `http://localhost:5173`.
