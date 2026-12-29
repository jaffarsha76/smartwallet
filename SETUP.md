# SmartWallet local setup

SmartWallet is served entirely by Spring Boot. The browser app and API share `http://localhost:8080`; no Node frontend server is required.

## Requirements

- Java 21
- Maven 3.9+
- MySQL 8

## Start the application

1. In MySQL Workbench, run `database/init.sql`. The script creates the database and applies account schema updates. Existing account profiles receive blank name/phone values that can be updated in Settings. Data from the removed payment-history feature is deleted.
2. Set your database environment variables in PowerShell:

   ```powershell
   $env:DB_USERNAME = "root"
   $env:DB_PASSWORD = "your-local-mysql-password"
   # Optional if you use a non-default database URL:
   $env:DB_URL = "jdbc:mysql://localhost:3306/smartwallet_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
   # Optional; defaults to 8080:
   $env:PORT = "8080"
   ```

3. Start Spring Boot:

   ```powershell
   Set-Location D:\SmartWallet\backend
   mvn spring-boot:run
   ```

4. Open `http://localhost:8080`, then register or sign in. The app, reports, and API are all served from this port.

## Reports and statements

- Use **Download statement (PDF)** on Reports to download the selected month’s statement. The statement includes the account name, email, and phone number.
- PDFs are generated in memory from database records and downloaded by the browser; the server does not save PDF files locally. After a restart, a statement can be generated again while its source records remain in the database. The statement-history panel was removed from the UI; PDFs are not kept as a separate server-side history.
- Report savings contribution is contributions less withdrawals recorded in `savings_transactions`. Closing balance preserves the wallet balance convention: cumulative income minus cumulative expenses.

The authenticated endpoints use the existing HTTP Basic login:

```text
PUT    /api/auth/profile
GET    /api/reports?month=YYYY-MM
GET    /api/reports/statement?month={month}&year={year}
```

The application sends no email or WhatsApp messages. Select English, Tamil, or Hindi in Settings; the selected language is retained in this browser.

## Verify

```powershell
Set-Location D:\SmartWallet\backend
mvn clean test
node --check .\src\main\resources\static\app.js
node --check .\src\main\resources\static\translations.js
```

Register with a name and 10-digit phone number, update the phone in Settings, and confirm the profile persists after signing in again. Change the language and refresh to verify it is retained. Generate a statement from Reports and check its PDF header. The Reports summary, category breakdown, chart, and monthly statement remain based on recorded transaction data.

## Render Docker deployment

Create a Render Web Service from the repository, select Docker as the runtime, and set **Root Directory** to `backend`. The Dockerfile builds with Java 21 and serves both the static frontend and API on Render's `PORT`.

Before the first deploy, create a `smartwallet_db` database in TiDB Cloud and apply `database/init.sql`. Set `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` in Render's environment settings. Use a TiDB Cloud JDBC URL with `sslMode=VERIFY_IDENTITY`, for example:

```text
jdbc:mysql://<TIDB_HOST>:4000/smartwallet_db?sslMode=VERIFY_IDENTITY&serverTimezone=UTC
```

Render supplies `PORT`; do not commit database credentials or `.env` files.

To build and run the container locally from the backend folder:

```powershell
docker build -t smartwallet .
docker run --rm -p 8080:8080 `
  -e DB_URL="jdbc:mysql://host.docker.internal:3306/smartwallet_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC" `
  -e DB_USERNAME="root" `
  -e DB_PASSWORD="your-local-mysql-password" `
  smartwallet
```

`host.docker.internal` allows the container to reach MySQL running on the Windows host. Replace the sample local credentials with your own; do not commit them.
