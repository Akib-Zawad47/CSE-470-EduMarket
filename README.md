# CSE-470-EduMarket

Unified EduMarket full-stack platform consolidating all team features into a single Spring Boot + React/Vite project.

## Screenshots

![Growth & Funnel Analytics Image](<Resources/screenshots/Growth & Funnel Analytics.png>)
![Ad Campaign Tracking & Audit Reports](<Resources/screenshots/Ad Campaign Tracking & Audit Reports.png>)
![EduMarket AI Chatbot](Resources/screenshots/chatbot.jpg)
![EduMarket Course Recommendation](Resources/screenshots/CourseRecommendation.jpg)

## Project Structure

```text
EduMarket/
├── backend-main/       # Spring Boot 4.1.2 (Java 21) API under com.team.edumarket.*
├── frontend/           # React 19 / Vite 8 portal (all routes & unified navigation)
├── ai-microservice/    # FastAPI microservice scaffold (Python)
├── database/           # PostgreSQL schema.sql, data.sql, and database_creation_query.sql
├── docs/               # Feature READMEs, EER/class diagrams, and project PDF
├── Resources/          # Project screenshots
├── .env.example        # Environment variable template (no real credentials)
└── LICENSE
```

## Quick Start

1. Copy values from `.env.example` into your environment (or `frontend/.env` for `VITE_API_BASE_URL`). Never commit `.env` files or secrets.
2. Create the PostgreSQL database using the scripts in `database/`.
3. **Backend**: `cd backend-main` → set `DB_PASSWORD` and `GOOGLE_GEMINI_API_KEY` → `./mvnw spring-boot:run`.
4. **Frontend**: `cd frontend` → `npm install` → `npm run dev`.
