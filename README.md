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

## Tech Stack (Configured)

- **Backend:** Java 21, Spring Boot 4.2.1 (Web, Security, Data JPA, Validation, Mail), Flyway, PostgreSQL (`backend/pom.xml`)
- **Frontend:** Scaffolded with `vite.config.js`, `App.jsx`, and `main.jsx` (`frontend/`)
- **Environment:** Copy `.env.example` to `.env` and configure PostgreSQL credentials (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`). `.env` is excluded via `.gitignore`.
