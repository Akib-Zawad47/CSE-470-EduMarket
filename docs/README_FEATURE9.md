# Feature 9: Student Acquisition Kanban Pipeline

A visual board that tracks prospective students from Lead to Attended Demo to Enrolled (or Lost). Cards are moved between stages by drag and drop.

## MVC mapping

| Part | Files |
|---|---|
| Model (data and business rules) | Lead, LeadRepository, LeadKanbanService |
| Controller | LeadKanbanController (plus GlobalExceptionHandler) |
| View | LeadKanbanPage.jsx |

## Endpoints

- `GET /api/leads/kanban`
- `POST /api/leads`
- `PATCH /api/leads/{leadId}/stage`
- `DELETE /api/leads/{leadId}`

## Business rules

- A new lead starts in the LEAD stage with a starting score.
- Leads move between LEAD, ATTENDED_DEMO, ENROLLED and LOST; an ENROLLED lead cannot be moved back to an earlier stage.
- A lead's score is adjusted when its stage changes.
- The board shows the number of leads per stage, the average score and the conversion rate (enrolled / total).

## Known limitations

- No login or role checks yet (Feature 1, RBAC, is not implemented): any user can create, move or delete leads.

## Folder layout

- `backend-main/` Spring Boot project (package `com.edumarket.core`: controllers, dto, models, repositories, services)
- `frontend/` React page for this feature
- `RUN_ME.md` how to run it
