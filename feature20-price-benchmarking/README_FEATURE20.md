# Feature 20: Competitor Price Benchmarking Tool

Staff record competitor prices for each course, and the tool compares them with EduMarket's price and shows the market position in a chart.

## MVC mapping

| Part | Files |
|---|---|
| Model (data and business rules) | CompetitorPrice, Course, CompetitorPriceRepository, CompetitorBenchmarkService |
| Controller | CompetitorBenchmarkController (plus GlobalExceptionHandler) |
| View | CompetitorBenchmarkPage.jsx |

## Endpoints

- `GET /api/benchmarks`
- `GET /api/benchmarks/course/{courseId}`
- `POST /api/benchmarks`
- `DELETE /api/benchmarks/{recordId}`

## Business rules

- Competitor prices are stored per course with the competitor name and an optional link.
- The report compares EduMarket's price with the average, lowest and highest competitor price.
- The market position (cheaper, competitive or more expensive) comes from how far EduMarket's price is from the average.

## Known limitations

- The chart is a snapshot of current prices, not a history over time.
- If a competitor price is entered twice (for example at two dates), both rows count in the average.
- The competitor link is not checked to start with http:// or https://.
- No login or role checks yet (Feature 1, RBAC).

## Folder layout

- `backend-main/` Spring Boot project (package `com.edumarket.core`: controllers, dto, models, repositories, services)
- `frontend/` React page for this feature
- `RUN_ME.md` how to run it
