# SmartWallet

SmartWallet is a personal finance application with a Spring Boot and MySQL backend and a vanilla HTML/CSS/JavaScript frontend served by Spring Boot from the same origin.

## Run locally

See [SETUP.md](SETUP.md) for database configuration, PowerShell environment variables, application startup, reports, and verification.

In short:

```powershell
Set-Location D:\SmartWallet\backend
mvn spring-boot:run
```

Then open `http://localhost:8080`. There is no separate frontend server.

## Stack

- Java 21, Spring Boot, Maven
- MySQL
- HTML, CSS, vanilla JavaScript
- OpenPDF for downloadable monthly statements

## Deploy on Render with TiDB Cloud

The backend serves the frontend from Spring Boot's `src/main/resources/static` folder, so deploy it as a single Docker web service. In Render, set the service root directory to `backend` and use the included `Dockerfile`.

Configure these Render environment variables:

- `DB_URL`: `jdbc:mysql://<TIDB_HOST>:4000/<DATABASE>?sslMode=VERIFY_IDENTITY&serverTimezone=UTC`
- `DB_USERNAME`: the TiDB Cloud database username
- `DB_PASSWORD`: the TiDB Cloud database password

Before the first deploy, create the `smartwallet_db` database in TiDB Cloud and apply [`database/init.sql`](database/init.sql). Use `smartwallet_db` as the database name in `DB_URL`.

Render supplies `PORT` automatically. Do not commit credentials; local values remain available as safe defaults, and `.env` is ignored by Git.

Build locally from `backend` with `docker build -t smartwallet .`. The statement endpoint generates each PDF in memory from database records and sends it to the browser; it does not save PDFs to the container filesystem.
