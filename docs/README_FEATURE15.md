# Feature 15: Student Referral & Reward Program

Students get an invite code. When a friend uses it and makes a first paid purchase, the inviter earns reward points that can be spent later.

## MVC mapping

| Part | Files |
|---|---|
| Model (data and business rules) | Referral, Student, ReferralRepository, StudentRepository, ReferralService, RewardService |
| Controller | ReferralController, RewardController (plus GlobalExceptionHandler) |
| View | ReferralRewardsPage.jsx (calls the API through services/referralApi.js) |

## Endpoints

- `POST /api/referrals/generate`
- `POST /api/referrals/apply`
- `POST /api/referrals/complete`
- `GET /api/referrals/mine`
- `GET /api/rewards/balance`
- `POST /api/rewards/redeem`

## Business rules

- Each row of the referrals table is one invite code; a student reuses their unused code instead of creating many.
- A code can be used once, not by its owner, not by a student who already used a code, and not by a student who has already bought a course.
- After the referred student's first PAID purchase, the referral becomes SUCCESSFUL and the inviter earns 50 points, once only.
- Points can be spent only if the student has enough, and the balance never goes below zero.

## Known limitations

- Checkout (Feature 12) must call ReferralService.completeReferral after a payment is PAID; until then the page has a demo button for it.
- No login or role checks yet (Feature 1, RBAC).

## Folder layout

- `backend-main/` Spring Boot project (package `com.edumarket.core`: controllers, dto, models, repositories, services)
- `frontend/` React page for this feature
- `RUN_ME.md` how to run it
