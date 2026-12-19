# How to run Feature 10 on your computer

## One-time setup
1. Install **JDK 17 or newer**, **Maven** and **Node.js 18 or newer**.
   Close and reopen VS Code afterwards, then check: `java -version`, `mvn -v`, `node -v`.
2. In pgAdmin, create the database `Edu_Market` and load `schema.sql`, then `data.sql`
   (both are in the shared `Database` folder).
3. Your PostgreSQL password is read from your computer, so no file needs editing.
   In the terminal, before starting the backend:

       $env:DB_PASSWORD='your_postgres_password'

## Start the backend (Terminal 1)

    cd backend-main
    mvn spring-boot:run

Wait for "Started EduMarketApplication". Test: open http://localhost:8080/api/cart/price-preview?studentId=4&courseIds=1 in the browser.
You should see JSON.

## Start the frontend (Terminal 2)

    cd frontend
    npm install
    npm run dev

Open http://localhost:5173 in the browser.

## Notes
- Every feature folder uses port 8080 for its backend, so run one backend at a time.
- To run the tests (if this feature has any): `cd backend-main` then `mvn test`.

## Common problems
- "password authentication failed": the DB_PASSWORD value is wrong, or it was set in a different terminal window.
- "database ... does not exist": the database must be named exactly `Edu_Market`.
- Page says it could not load: the backend is not running or is not on port 8080.
