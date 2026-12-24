# GS E&C Document Portal

Document management portal for GS E&C.

## Project Structure

```text
GS-EC-DOCUMENT-PORTAL/
├── backend/
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/
│   │   │   │   └── com/
│   │   │   │       └── company/
│   │   │   │           └── portal/
│   │   │   │               ├── audit/
│   │   │   │               ├── config/
│   │   │   │               ├── controller/
│   │   │   │               ├── dto/
│   │   │   │               ├── entity/
│   │   │   │               ├── exception/
│   │   │   │               ├── mapper/
│   │   │   │               ├── notification/
│   │   │   │               ├── repository/
│   │   │   │               ├── security/
│   │   │   │               ├── service/
│   │   │   │               ├── storage/
│   │   │   │               ├── validation/
│   │   │   │               └── PortalApplication.java
│   │   │   └── resources/
│   │   │       ├── db/
│   │   │       │   └── migration/
│   │   │       ├── application.yml
│   │   │       ├── messages_en.properties
│   │   │       ├── messages_fr.properties
│   │   │       └── messages_ko.properties
│   │   └── test/
│   ├── Dockerfile
│   └── pom.xml
├── docs/
│   ├── architecture/
│   ├── database/
│   └── user-guide/
├── frontend/
│   ├── public/
│   ├── src/
│   │   ├── assets/
│   │   ├── components/
│   │   ├── context/
│   │   ├── hooks/
│   │   ├── i18n/
│   │   ├── layouts/
│   │   ├── pages/
│   │   ├── routes/
│   │   ├── services/
│   │   ├── styles/
│   │   ├── utils/
│   │   ├── App.jsx
│   │   └── main.jsx
│   ├── package.json
│   └── vite.config.js
├── .env.example
├── .gitignore
├── docker-compose.yml
└── README.md
```

> Note: Empty placeholder directories contain `.gitkeep` files so Git tracks and preserves the full folder structure.

## Tech Stack

- **Backend:** Java 25, Spring Boot 4.2.1 (Web, Security, Data JPA, Validation, Mail), Flyway, PostgreSQL (`backend/pom.xml`)
- **Frontend:** React and Vite (`frontend/`)
- **Environment:** Copy `.env.example` to `.env` and configure PostgreSQL credentials (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`). `.env` is excluded via `.gitignore`.

## Run with Docker

Docker runs the portal, backend and PostgreSQL together; Java, Maven, Node.js and PostgreSQL do not need to be installed.

1. Copy `.env.example` to `.env` and fill it in. `DB_URL` is ignored by Docker. On a new, empty database `PORTAL_ADMIN_USERNAME` must be an email address.
2. Only when moving an existing installation on this computer into Docker, run this once before the first start:

   ```powershell
   powershell -ExecutionPolicy Bypass -File scripts\import-into-docker.ps1
   ```

3. Stop any copy started with `npm run dev` or `npm run serve`, then start the portal:

   ```powershell
   docker compose up -d --build
   ```

The portal is on port 5173, or `PORTAL_PORT` if set in `.env`. Run the same command again after changing code or `.env`. Use `docker compose logs -f backend` to read logs and `docker compose down` to stop.

The database and uploaded files live in the Docker volumes `db-data` and `uploads`. **`docker compose down -v` deletes both.** `DB_PASSWORD` is only applied when the database volume is first created.

## Demo on Render

`render.yaml` and `Dockerfile.render` run the portal as one free Render web service with a free PostgreSQL database. In Render choose **New > Blueprint**, select this repository, and fill in the values it asks for.

This is for short demos only: the portal visits itself every 10 minutes (`PORTAL_KEEP_AWAKE`) because Render puts free services to sleep after 15 minutes without visitors, and Render deletes the free database after 30 days (plus a 14-day grace period). Files are kept in that database, which holds 1 GB. The free plan blocks the usual email ports, so `render.yaml` uses Brevo on port 2525.

## Run Locally

Start the backend from `backend/` with Java 25 and Maven:

```powershell
mvn spring-boot:run
```

Start the frontend from `frontend/`:

```powershell
npm install
npm run dev
```

To share the portal on the office network, stop `npm run dev` and use `npm run serve` instead. It builds the portal and serves it on port 5173 of this computer's network address. Run it again after changing the frontend. Allow inbound TCP port 5173 in Windows Firewall, and set `PORTAL_BASE_URL` to `http://<this computer's IP>:5173`.

The document workflow stores file bytes in `backend/uploads/` by default and document metadata in PostgreSQL. Set `PORTAL_STORAGE_LOCATION` to change the storage directory. Uploads are limited to 25 MB. Set `PORTAL_ADMIN_USERNAME` and `PORTAL_ADMIN_PASSWORD` in `.env` before the first backend startup to create the initial administrator; use a unique password of at least 12 characters and no more than 72 UTF-8 bytes. The bootstrap credentials are only used when the database has no admin account. `PORTAL_ADMIN_USERNAME` must be an email address.

Usernames are email addresses. When an admin creates an account, the new user is emailed a link to create their own password. The link works once and expires after 72 hours; admins can send a new one. If the email cannot be sent, the account is not created. Accounts from before this change keep their old username until they add an email in Settings, which then becomes their username.

**Folder uploads:** on the Documents page a user can choose a whole folder. Its subfolders are recreated and its files uploaded one at a time (25 MB each); choosing the same folder again skips files that are already there. These uploads do not notify other users. `PORTAL_STORAGE_LIMIT_MB` refuses new files above a database size when files are stored in the database.

Admins can reset a user's password from the user list; the new temporary password is emailed to that user. They can also disable and re-enable accounts, except their own. A disabled user is refused from their next request.

Every document belongs to a folder, records who uploaded it, and can have an optional description. All signed-in users can see every folder and document, but only the uploader or an admin can delete a document. Any user can create folders, choose the folder when uploading, and move documents between folders. Only admins can rename folders. Deleting a folder deletes everything inside it: admins can delete any folder, other users only folders they created that hold nothing from other people.

The Inbox sends messages, optionally with one attachment, to portal users and any email address. Portal users receive a message in their inbox and by email; other addresses receive email only.

Email needs `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD` and `MAIL_FROM` in `.env`. For Gmail, `MAIL_PASSWORD` is a Google App Password. Set `PORTAL_BASE_URL` to the address users open, because new-account emails include it.

Hosts that block email connections, such as Render's free plan, can send from Gmail through a Google script instead: follow the steps in `scripts/gmail-sender.gs`, including `MAIL_SCRIPT_URL`. It takes priority over the settings above. A personal Gmail account can send to 100 recipients a day this way.

Signing in sets a cookie that page scripts cannot read, so refreshing keeps people signed in: until the browser closes (12 hours at most), or for 30 days with "Keep me signed in". Changing a password or disabling an account ends its other sign-ins.

The portal can be installed as an app on phones and computers from the sign-in page or Settings. Browsers only allow this over HTTPS or on `localhost`. Documents are never kept on the device for offline use.

The API supports authenticated profile and password updates, document upload, listing and search, folder assignment, download, deletion, document forwarding, upload notifications, and folder management. Admin-only endpoints support account creation and listing. The public health endpoint is `GET /api/health`.
