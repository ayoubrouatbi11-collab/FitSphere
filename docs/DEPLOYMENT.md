# FitSphere — Deployment Guide

This guide puts FitSphere online with free services, one part at a time, and then explains how to run it on your own computer and how to adapt it to a real gym.

The three parts are independent. Each one lives in its own folder and is hosted by its own service:

| Part | Folder | What it is | Free host used here |
|---|---|---|---|
| Database | `database/` | MySQL schema and demo data | TiDB Cloud Starter (MySQL-compatible) |
| Backend | `backend/` | Java 17 servlets on Tomcat 10.1, packaged with Docker | Render (free web service) |
| Frontend | `frontend/` | React + Vite site | Vercel |

How they talk to each other once deployed:

```text
Browser ──► Vercel (frontend/)
              │  every call to /api/... is forwarded by frontend/vercel.json
              ▼
            Render (backend/)  ──JDBC + TLS──►  TiDB Cloud (database/)
```

The browser only ever talks to the Vercel address. That is deliberate: the login cookie then belongs to your own site, so it works in every browser without extra settings.

**Do the parts in this order: Database, then Backend, then Frontend.** Each part needs a value produced by the one before it. Plan about 40 minutes for the first time.

Menu names on these sites change from time to time. If a label is slightly different from what is written here, look for the closest match.

---

## Before you start: put the project on GitHub

1. Create a free account on github.com if you do not have one.
2. Create a new **empty** repository named `gym_management` (no README, no .gitignore: the project already has them). Private is fine.
3. In a terminal opened in the project folder:

   ```bash
   git init
   git add .
   git commit -m "feat: FitSphere full implementation"
   git branch -M main
   git remote add origin https://github.com/YOUR_USERNAME/gym_management.git
   git push -u origin main
   ```

4. Refresh the GitHub page. You should see `backend/`, `database/`, `docs/`, `frontend/` and the root files.

Never commit a real `.env` file. The project's `.gitignore` already excludes it.

---

## Part A — Database (TiDB Cloud Starter)

TiDB Cloud Starter is a free hosted database that speaks the MySQL protocol, so the backend's MySQL driver and SQL work with it unchanged. It asks for no bank card.

### A1. Create the cluster

1. Go to tidbcloud.com and sign up (Google, GitHub or email).
2. After sign-up a free cluster is usually created for you. If not: **Create Cluster** → plan **Starter** → pick the region closest to you (for Tunisia: **Frankfurt, eu-central-1**) → name it `fitsphere` → **Create**. It is ready in under a minute.

### A2. Create the database

1. Open the cluster, then open **SQL Editor** in the left menu.
2. Run this single statement:

   ```sql
   CREATE DATABASE fitsphere CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
   ```

You do not need to create the tables by hand. The backend does it on its first start (step B3, `DB_AUTO_INIT=true`): it runs `database/schema.sql`, then `database/seed.sql`, and only when the `users` table is empty, so a restart never duplicates or erases data.

### A3. Get the connection details

1. Click **Connect** (top right of the cluster page).
2. Choose **Public** as the connection type and **General** under "Connect With".
3. Click **Generate Password**. The password is shown **once**: copy it somewhere safe now.
4. Note the three values shown: **HOST** (ends in `tidbcloud.com`), **USERNAME** (looks like `3kXyZ12AbCdEfGh.root`) and the **PASSWORD**. The port is `4000`.

### A4. Write down the three backend values

| Name | Value |
|---|---|
| `DB_URL` | `jdbc:mysql://HOST:4000/fitsphere?sslMode=VERIFY_IDENTITY` (replace `HOST`) |
| `DB_USERNAME` | the username from A3, including the part before `.root` |
| `DB_PASSWORD` | the password from A3 |

Example of a finished `DB_URL`:

```text
jdbc:mysql://gateway01.eu-central-1.prod.aws.tidbcloud.com:4000/fitsphere?sslMode=VERIFY_IDENTITY
```

The `?sslMode=VERIFY_IDENTITY` part is required: TiDB Cloud refuses unencrypted connections.

**Check:** you have one database named `fitsphere` (empty for now) and the three values above. Part A is done.

---

## Part B — Backend (Render)

Render builds `backend/Dockerfile` straight from GitHub: it compiles the WAR with Maven and runs it on Tomcat 10.1. You install nothing on your computer.

### B1. Create the service

1. Go to render.com and sign up with your GitHub account.
2. **New** → **Web Service** → connect the `gym_management` repository (authorize Render for that repository when asked).

### B2. Fill in the form

| Field | Value |
|---|---|
| Name | `fitsphere-api` (this becomes the address; if the name is taken, Render adds a suffix) |
| Region | Frankfurt (same area as the database) |
| Branch | `main` |
| Root Directory | **leave empty** |
| Language / Runtime | **Docker** |
| Dockerfile Path | `backend/Dockerfile` |
| Instance Type | **Free** |

Root Directory must stay empty because the image also copies the `database/` folder, which sits next to `backend/`.

### B3. Add the environment variables

In the **Environment Variables** section add:

| Key | Value |
|---|---|
| `DB_URL` | from A4 |
| `DB_USERNAME` | from A4 |
| `DB_PASSWORD` | from A4 |
| `DB_AUTO_INIT` | `true` |
| `APP_TIMEZONE` | `Africa/Tunis` |

`APP_TIMEZONE` is the gym's time zone. "Today" and "now" in subscription validity and booking rules are computed in that zone, wherever the servers are.

Under **Advanced**, set **Health Check Path** to `/fitsphere/api/plans`.

### B4. Deploy and check

1. Click **Create Web Service**. The first build takes 5 to 10 minutes. Watch the **Logs** tab.
2. When the status is **Live**, copy the service address shown at the top, for example `https://fitsphere-api.onrender.com`.
3. Open this in your browser (your address, plus `/fitsphere/api/plans`):

   ```text
   https://fitsphere-api.onrender.com/fitsphere/api/plans
   ```

   You should see a JSON list with three plans (Monthly, Quarterly, Semester). That proves the backend runs, reached the database, created the tables and loaded the demo data.

**Keep the service address**: the frontend needs it in Part C.

### B5. If it does not work

| What you see | Cause and fix |
|---|---|
| Build fails early with "Dockerfile not found" | Root Directory is not empty, or Dockerfile Path is not `backend/Dockerfile`. |
| Log says `Missing required database environment variable: DB_URL` (or `DB_USERNAME`, `DB_PASSWORD`) | That variable is missing or misspelled in B3. Add it, then **Manual Deploy**. |
| `/fitsphere/api/plans` returns `{"error":"INTERNAL_SERVER_ERROR"...}` | The backend cannot use the database. Check the log line just above: wrong password or username, `fitsphere` database not created (A2), or `?sslMode=VERIFY_IDENTITY` missing from `DB_URL`. |
| `Access denied for user` | Username copied without its prefix, or the password was regenerated in TiDB after you copied it. |
| Page loads for about a minute, then works | Normal on the free plan, see "Limits of the free setup" below. |

---

## Part C — Frontend (Vercel)

### C1. Point the frontend at your backend

Open `frontend/vercel.json`. Find this line:

```json
"destination": "https://REPLACE-WITH-YOUR-BACKEND.onrender.com/fitsphere/api/:path*"
```

Replace `REPLACE-WITH-YOUR-BACKEND.onrender.com` with the host of your Render service from B4 (keep everything after it). Example:

```json
"destination": "https://fitsphere-api.onrender.com/fitsphere/api/:path*"
```

Save, then:

```bash
git add frontend/vercel.json
git commit -m "chore: point frontend at deployed backend"
git push
```

This is the only file you ever edit to connect the frontend to a backend.

### C2. Create the Vercel project

1. Go to vercel.com and sign up with your GitHub account.
2. **Add New** → **Project** → import `gym_management`.
3. **Root Directory**: click **Edit** and choose `frontend`. This step is essential.
4. Framework Preset is detected as **Vite**. Leave build settings and environment variables untouched (`frontend/.env.production` already sets what is needed).
5. Click **Deploy**. It takes about a minute.

### C3. Check

Open the address Vercel gives you (for example `https://gym-management-xyz.vercel.app`).

1. The home page shows the schedule board, plans and trainers. If the backend was asleep, the page says it is waking the server; wait up to a minute.
2. Log in with a demo account:

   | Role | Email | Password |
   |---|---|---|
   | Administrator | `admin@fitsphere.com` | `Admin123!` |
   | Member (active subscription) | `amira@fitsphere.com` | `Member123!` |
   | Member (expired subscription) | `salma@fitsphere.com` | `Member123!` |

3. As Amira, book a class, then cancel it. As admin, create a member and open the Payments page.

If login always fails with "Cannot reach the server" or a 404, the address in `frontend/vercel.json` is wrong (C1). Fix it and push; Vercel redeploys by itself.

---

## Updating the site later

Both hosts redeploy automatically on every `git push` to `main`:

- a change under `frontend/` is live on Vercel in about a minute;
- a change under `backend/` or `database/` triggers a new Render build (5 to 10 minutes).

Changing `database/schema.sql` or `seed.sql` does **not** alter a database that already has data. To reload the demo data from scratch: in the TiDB SQL Editor run `DROP DATABASE fitsphere;` then the `CREATE DATABASE` statement from A2, then in Render use **Manual Deploy → Restart service**.

---

## Limits of the free setup

These are fine for a school project and a presentation. Know them before the demo.

1. **The backend sleeps.** A free Render service stops after 15 minutes without traffic and takes about a minute to wake on the next request. The site shows a "waking up" message meanwhile. **Open the site two minutes before presenting.**
2. **Sleep logs everyone out.** Sessions are kept in the server's memory, as the architecture specifies. When the service sleeps or redeploys, users simply log in again. No data is lost.
3. **TiDB is MySQL-compatible, not MySQL itself.** The project's SQL was written for MySQL 8 and uses only features TiDB supports. One difference: TiDB may accept `CHECK` constraints without enforcing them. The backend validates the same rules before every write, so this does not weaken the application.
4. **Free quotas.** Render: 750 running hours per month. TiDB Starter: 5 GiB of storage and a monthly request allowance. A gym-sized application stays far below both.

---

## Running everything on your own computer

Use this for development, or to present without internet.

**Install once:** JDK 17, Apache Maven, Apache Tomcat 10.1, MySQL 8, Node.js 18 or newer.

### 1. Database

```bash
mysql -u root -p -e "CREATE DATABASE fitsphere CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"
mysql -u root -p fitsphere < database/schema.sql
mysql -u root -p fitsphere < database/seed.sql
```

### 2. Backend

```bash
cd backend
mvn clean package
```

Copy `backend/target/fitsphere.war` into Tomcat's `webapps` folder.

Give Tomcat the database settings. On Windows, create `%CATALINA_HOME%\bin\setenv.bat`:

```bat
set DB_URL=jdbc:mysql://localhost:3306/fitsphere
set DB_USERNAME=root
set DB_PASSWORD=your_mysql_password
```

On Linux or macOS, create `$CATALINA_HOME/bin/setenv.sh` with the same three lines written as `export NAME=value`.

Start Tomcat (`bin\startup.bat` or `bin/startup.sh`) and open `http://localhost:8080/fitsphere/api/plans`.

### 3. Frontend

```bash
cd frontend
npm install
npm run dev
```

Open `http://localhost:3000`. Keep that exact port: the backend allows cross-origin calls from `http://localhost:3000` only.

### 4. Optional: run the API test suite

With the backend running on a freshly seeded database:

```bash
node backend/api-tests/run.mjs
```

It runs 175 checks (authentication, permissions, the member-creation transaction, booking concurrency, soft delete) and prints what failed, if anything. It writes test data, so reload the demo data afterwards. To test a deployed backend: `API_URL=https://YOUR-SERVICE.onrender.com/fitsphere/api node backend/api-tests/run.mjs`.

---

## Adapting FitSphere to a real gym

The parts are separate so that each can change without touching the others.

### What to change, and where

| You want to change | Edit | Part |
|---|---|---|
| Gym name, slogan, opening hours, address, phone, currency | `frontend/src/utils/gym.js` (one file) | Frontend |
| Colours and fonts | the variables at the top of `frontend/src/index.css` | Frontend |
| Logo | `frontend/src/components/common/Logo.jsx`, `frontend/public/favicon.svg` | Frontend |
| Plans, trainers, classes, members | Nothing to edit: the administrator manages them in the app | none |
| The data a new installation starts with | `database/seed.sql` | Database |
| The gym's time zone | `APP_TIMEZONE` environment variable | Backend |
| Where the database is | `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` environment variables | Backend |
| Where the backend is | one line in `frontend/vercel.json` | Frontend |
| A business rule (for example a booking limit) | the matching servlet in `backend/src/main/java/com/fitsphere/servlet/`, after updating `docs/` | Backend |

### Before real members use it

1. **Start from clean data.** Reduce `database/seed.sql` to one administrator row and your real plans, then load it into a new, empty database. Do not go live with the demo accounts: their passwords are public in this repository.
2. **Set a private administrator password.** The seed stores a BCrypt hash, not the password. The API contract currently gives the password-change endpoint to members only, so an administrator cannot change it from the interface. Until the team extends the contract, put your own BCrypt hash (`$2a$`, cost 10) in the seed before loading it.
3. **Use an always-on backend.** Move the Render service to a paid instance, or run the same `backend/Dockerfile` on any server that runs Docker. Nothing in the code changes.
4. **Choose the database you want to rely on.** Any MySQL 8 server works: a managed one (Aiven's entry MySQL plan is about 5 USD a month) or the gym's own. Only the three `DB_*` variables change. For a plain MySQL server the URL is `jdbc:mysql://HOST:3306/fitsphere`.
5. **Turn off auto-initialisation** once the tables exist: set `DB_AUTO_INIT=false`, or delete the variable.
6. **Set up backups** with your database provider. Payments and subscriptions are business records.
7. **Add your domain** in Vercel (Project → Settings → Domains). The backend needs no change because browsers only talk to the Vercel address.
8. **Keep one backend instance.** Sessions live in memory, so running two instances behind a load balancer would log users out at random.

---

## Reference: backend environment variables

| Variable | Required | Default | Purpose |
|---|---|---|---|
| `DB_URL` | yes | none | JDBC address of the database |
| `DB_USERNAME` | yes | none | Database user |
| `DB_PASSWORD` | yes | none | Database password |
| `APP_TIMEZONE` | no | `Africa/Tunis` | Gym time zone used for "today" and "now" |
| `CORS_ALLOWED_ORIGINS` | no | `http://localhost:3000` | Comma-separated origins allowed to call the API directly from a browser. Not needed behind the Vercel proxy. |
| `DB_AUTO_INIT` | no | `false` | `true`: create tables and load `seed.sql` at startup when `users` is empty |
| `DB_SCRIPTS_DIR` | no | `/opt/fitsphere/database` | Folder holding `schema.sql` and `seed.sql` for auto-initialisation (set by the Docker image) |

If a required variable is missing, the backend refuses to start and logs `Missing required database environment variable: <NAME>`.
