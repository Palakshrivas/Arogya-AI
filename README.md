# Arogya-AI

Arogya-AI Backend & Learning Platform.

## Local Setup

### Backend Configuration
1. Navigate to `backend/backend/src/main/resources/`.
2. Copy `application-local.properties.example` to `application-local.properties`:
   ```bash
   cp application-local.properties.example application-local.properties
   ```
3. Open `application-local.properties` and fill in your local development values:
   - `JWT_SECRET`: A secure random secret key (at least 64 characters).
   - `DB_PASSWORD`: Your local MySQL database password.
   - *(Optional)* Uncomment and configure `app.admin.email` and `app.admin.password` if you wish to initialize the first ADMIN user on startup.
4. Note that `application-local.properties` is ignored by Git to prevent secrets from being tracked.
