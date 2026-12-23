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

Usernames are email addresses. When an admin creates an account, the portal generates a temporary password and emails it to the new user; if the email cannot be sent, the account is not created. Accounts from before this change keep their old username until they add an email in Settings, which then becomes their username.

Admins can reset a user's password from the user list; the new temporary password is emailed to that user.

Every document belongs to a folder, records who uploaded it, and can have an optional description. All signed-in users can see every folder and document, but only the uploader or an admin can delete a document. Any user can create folders, choose the folder when uploading, and move documents between folders. Only admins can rename or delete folders, and only empty folders can be deleted.

The Inbox sends messages, optionally with one attachment, to portal users and any email address. Portal users receive a message in their inbox and by email; other addresses receive email only.

Email needs `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD` and `MAIL_FROM` in `.env`. For Gmail, `MAIL_PASSWORD` is a Google App Password. Set `PORTAL_BASE_URL` to the address users open, because new-account emails include it.

The API supports authenticated profile and password updates, document upload, listing and search, folder assignment, download, deletion, document forwarding, upload notifications, and folder management. Admin-only endpoints support account creation and listing. The public health endpoint is `GET /api/health`.
