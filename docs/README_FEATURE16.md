# Feature 16: Affiliate & Influencer Tracking

Approved partners promote courses with their referral code. Clicks are tracked, paid enrollments are attributed to the partner, and two-tier commissions are calculated.

## MVC mapping

| Part | Files |
|---|---|
| Model (data and business rules) | Affiliate, AffiliateClick, Course, AffiliateRepository, AffiliateClickRepository, AffiliateTrackingService, CourseService |
| Controller | AffiliateController, CourseController (plus GlobalExceptionHandler) |
| View | AffiliateTrackingPage.jsx |

## Endpoints

- `GET /api/affiliates`
- `GET /api/affiliates/{affiliateId}/dashboard`
- `POST /api/affiliates/track-click`
- `POST /api/affiliates/attribute`
- `PATCH /api/affiliates/{affiliateId}/status`
- `GET /api/courses`

## Business rules

- Only APPROVED affiliates can have clicks tracked and earn commission.
- A click is recorded against the affiliate code and a course; a paid enrollment can then be attributed to that click.
- Tier-1 commission = revenue from the affiliate's attributed paid enrollments x the affiliate's commission rate.
- Tier-2: an upline affiliate earns a smaller share (25% of their own rate) on their direct downline's paid revenue.

## Known limitations

- An enrollment can currently be attributed to more than one click, which could count its revenue twice.
- Clicks are not de-duplicated, so they can be inflated.
- No login or role checks yet (Feature 1, RBAC): anyone can approve an affiliate.

## Folder layout

- `backend-main/` Spring Boot project (package `com.edumarket.core`: controllers, dto, models, repositories, services)
- `frontend/` React page for this feature
- `RUN_ME.md` how to run it
