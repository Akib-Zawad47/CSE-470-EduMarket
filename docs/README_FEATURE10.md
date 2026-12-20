# Feature 10: Targeted Discount & Promotion Engine

Calculates the price of each course in a cart after applying early-bird, coupon, time-limited and bundle promotions.

## MVC mapping

| Part | Files |
|---|---|
| Model (data and business rules) | Promotion, Course, PromotionRepository, DiscountCalculationService, CourseService |
| Controller | PricingController, CourseController (plus GlobalExceptionHandler) |
| View | PricePreviewPage.jsx (calls the API through services/pricingApi.js) |

## Endpoints

- `GET /api/cart/price-preview`
- `GET /api/courses`

## Business rules

- promotions.discount_value is a fixed amount of money taken off the course price.
- EARLY_BIRD promotions apply automatically while they are ACTIVE and today is inside their dates.
- COUPON and TIME_LIMITED promotions apply only when the student types the matching coupon code.
- BUNDLE promotions need the matching code and at least 2 courses in the cart.
- Only the best (largest) promotion applies to each course: promotions do not stack.
- Expired, disabled or out-of-date promotions never apply, and the final price never goes below zero.

## Known limitations

- A wrong or expired coupon code is silently ignored (no error message yet).
- There is no usage limit or one-use-per-student rule yet.
- No login or role checks yet (Feature 1, RBAC).

## Folder layout

- `backend-main/` Spring Boot project (package `com.edumarket.core`: controllers, dto, models, repositories, services)
- `frontend/` React page for this feature
- `RUN_ME.md` how to run it
