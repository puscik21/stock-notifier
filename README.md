# Stock Notifier

A service for distributing stock-market news notifications.

## Run and verify

Requires JDK 25 (also select it as the Gradle JVM in IntelliJ) and running Docker.

```bash
docker compose up -d
./gradlew bootRun --args='--spring.profiles.active=local'
```

- Health: http://localhost:8080/actuator/health
- Sample API requests: open the [`http/`](http/) folder as a collection in Bruno.
- PostgreSQL shell: `./scripts/db-connect.sh`
- Stop database: `docker compose down` (retains data).
- Verify: `./gradlew check` (Testcontainers needs Docker and starts its own database).
- Format: `./gradlew spotlessApply`

IntelliJ formatter: **Settings → Editor → Code Style → Java → Scheme → Import Scheme → Eclipse XML Profile**, select `config/formatter.xml`.

If port 5432 is already in use, change the host port in `compose.yaml` and the datasource URL in `src/main/resources/application-local.yaml`.

Configure local recipients in `src/main/resources/application-local.yaml`. The `local` and `test` profiles enable the in-memory fake via `notification.fake-provider.enabled`. The scheduler is controlled by `notification.worker.enabled`, which the `local` profile enables. When no `NotificationProvider` is configured, deliveries stay pending.

For non-local environments, configure `notification.recipients` and supply database settings via `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` and `SPRING_DATASOURCE_PASSWORD`.

## GitHub ruleset

The default branch's ruleset is saved in [`github/rulesets/protect-default-branch.json`](github/rulesets/protect-default-branch.json). To restore it, after CI has run successfully, go to **Settings → Rules → Rulesets → New ruleset → Import a ruleset** and confirm the required `verify` check from GitHub Actions.
