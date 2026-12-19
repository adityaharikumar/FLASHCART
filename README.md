# FlashCart Day 4
Extract into a fresh folder. Open this folder in VS Code. Start Docker Desktop and use a JDK 21 installation with JAVA_HOME set. Maven needs internet access on first use.

In PowerShell from the folder containing this file, use the previous Docker Compose name to reuse the Day 3 database if it was started under flashcart-day3-fixed. Check docker compose ls first if unsure.

    $env:COMPOSE_PROJECT_NAME = 'flashcart-day3-fixed'
    powershell -NoProfile -ExecutionPolicy Bypass -File .\setup.ps1

The script starts PostgreSQL on 5433, runs Maven clean compile, creates a temporary JWT secret if needed and starts the API on 8080. Keep this window open. Log in again after a key change.

In a second terminal from this folder run

    $env:COMPOSE_PROJECT_NAME = 'flashcart-day3-fixed'
    Invoke-RestMethod http://localhost:8080/actuator/health

See Day4-guide.md for optional test commands. Its coding sections describe the previous build and are already implemented. The uploaded empty V7 is preserved. V8 adds the checkout indexes. Do not reapply the SQL or overwrite the repaired sources. Address creation accepts addressLine and the older addressLine1 spelling. The regression suite writes local test records.

Stop the backend with Ctrl+C. Use docker compose stop in the same Compose project to preserve data.
