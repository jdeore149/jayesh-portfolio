# Jayesh Vivek Deore — Personal Portfolio (Java 23 + Supabase)

A Classic Corporate / Professional personal portfolio website for **Jayesh Vivek Deore**, served by a zero-dependency Java 23 HTTP backend (`com.sun.net.httpserver.HttpServer`) with **Supabase** PostgreSQL integration for saving contact inquiries.

## Features

- **Hero & Executive Summary**: Highlights Jayesh's **Computer Engineer · Freelancer** profile, **Diploma in Computer Technology (BVJNIOT College)**, current studies at **KSE**, and focus on **Learning Java Backend**.
- **Clickable Portrait Avatars & Modal**: Click the portrait avatar in the header or Executive Summary card to open the full photo; click anywhere on the photo/overlay to close it.
- **About Me & Credentials**: Structured overview of education, technical focus, and working principles.
- **Direct Contact & Supabase Inquiry Storage**: Phone (`9356940299`), email (`jdeore149@gmail.com`) with copy buttons, and a contact form backed by `POST /api/contact` -> Supabase `inquiries` table.
- **Java 23 REST Endpoints**:
  - `GET /api/health` — Returns live Java runtime & Supabase configuration status
  - `GET /api/profile` — Returns structured JSON profile data
  - `POST /api/contact` — Validates and persists inquiries to Supabase (`inquiries` table)
  - `GET /api/inquiries` — Lists recent inquiries from Supabase (requires `X-Admin-Token` matching `ADMIN_TOKEN` in `.env`)

## Supabase Setup (2 Minutes)

1. Open your **Supabase Dashboard** -> **SQL Editor**, and run the SQL in `supabase/schema.sql`.
2. Copy `.env.example` to `.env`:
   ```powershell
   Copy-Item .env.example .env
   ```
3. Open `.env` and paste your project credentials from **Supabase Dashboard -> Project Settings -> API**:
   ```env
   SUPABASE_URL=https://your-project-ref.supabase.co
   SUPABASE_KEY=your-supabase-anon-or-service-role-key
   SUPABASE_TABLE=inquiries
   ADMIN_TOKEN=your-strong-admin-secret
   ```
   > Use the `service_role` key in `.env` (kept strictly server-side on your Java backend) if you also want to read stored inquiries via `GET /api/inquiries`. Never expose `service_role` in frontend JS.

## How to Run

Requires **Java 23** (no Maven or Gradle needed).

### PowerShell
```powershell
.\run.ps1 8090
```

### Command Prompt
```cmd
run.bat 8090
```

### Manual Compile & Run
```powershell
mkdir out -Force
javac -d out src\com\jayesh\portfolio\*.java
java -cp out com.jayesh.portfolio.PortfolioServer 8090
```

Then open **http://localhost:8090** in your browser.
