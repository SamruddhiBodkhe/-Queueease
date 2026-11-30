# QueueEase

A queue and token system for clinics, banks, and government offices. Customers take a token, staff call the line forward, and a public screen shows who is being served. The browser does not poll: the API publishes a change, and a Socket.IO gateway pushes it.

```mermaid
flowchart LR
  Browser[React app]
  API[Spring Boot core API]
  MySQL[(MySQL)]
  Redis[(Redis)]
  Gateway[realtime-gateway]
  Worker[notification-service]

  Browser -->|REST /api/v1| API
  Browser -->|Socket.IO| Gateway
  API --> MySQL
  API -->|INCR, sorted sets, pub/sub, jobs| Redis
  Gateway -->|subscribe queue.events| Redis
  Gateway -->|snapshot| API
  Worker -->|BullMQ notifications| Redis
  Worker -->|SMS, email, in-app| Redis
  Worker --> MySQL
```

Spring Boot is the only writer of queue state. The Node services deliver events and messages. They do not create, reorder, or close tokens.

## Layout

```
smart-queue/
  core-api/              Java 17, Spring Boot 3, Flyway, Redis, OpenAPI
  realtime-gateway/      Socket.IO, Redis adapter, snapshot on join
  notification-service/  BullMQ worker, Twilio, SMTP, console mock
  frontend/              React, Vite, TanStack Query, Tailwind, Recharts
  k8s/                   Kustomize base plus dev and prod overlays
  docker-compose.yml
```

## Run it locally

Requirements: JDK 17, Maven, Node.js 20+, Docker.

```powershell
cd smart-queue
docker compose up -d mysql redis
```

Wait until both containers are healthy, then start the three processes:

```powershell
$env:JAVA_HOME = "C:\path\to\jdk-17"
$env:DB_URL = "jdbc:mysql://localhost:3306/smartqueue?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
$env:DB_USER = "queue"
$env:DB_PASSWORD = "queue"
$env:REDIS_HOST = "localhost"
cd core-api
mvn spring-boot:run
```

```powershell
cd realtime-gateway
npm install
npm run dev
```

```powershell
cd notification-service
npm install
npm run dev
```

```powershell
cd frontend
npm install
npm run dev
```

Open http://localhost:5173. The seeded clinic is Greenview Community Clinic.

| Who | Email | Password |
| --- | --- | --- |
| Admin | admin@greenview.example | Admin@12345 |
| Counter 1 | staff1@greenview.example | Staff@12345 |
| Counter 2 | staff2@greenview.example | Staff@12345 |

Walk-in visitors do not need an account. The customer page asks for a name and phone, then keeps a short-lived guest token in the browser session.

Swagger UI: http://localhost:8080/swagger-ui.html

Health: http://localhost:8080/actuator/health/readiness

The whole stack, including the built frontend on port 8088, is `docker compose up --build`.

## Environment

| Variable | Used by | Purpose |
| --- | --- | --- |
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | core-api, worker | MySQL |
| `REDIS_HOST`, `REDIS_PORT`, `REDIS_URL` | API and Node | Redis 7 |
| `JWT_SECRET` | API and gateway | HMAC secret, at least 32 bytes. Same value in both. |
| `CORS_ORIGINS` | API and gateway | Browser origins |
| `TOKEN_RATE_LIMIT` | API | Token creates per IP per minute. Default 30. |
| `TWILIO_ACCOUNT_SID`, `TWILIO_AUTH_TOKEN`, `TWILIO_FROM` | worker | Real SMS. Empty values use the console mock. |
| `SMTP_HOST`, `SMTP_PORT`, `SMTP_USER`, `SMTP_PASS`, `SMTP_FROM` | worker | Real email. Empty host uses the console mock. |

## API examples

Guest token:

```http
POST /api/v1/auth/guest
{"name":"Meera Shah","phone":"9810099000","orgId":1}
```

```http
POST /api/v1/tokens
Authorization: Bearer <guest>
{"orgId":1,"serviceId":1,"customerName":"Meera Shah","customerPhone":"9810099000","priorityLevel":"NORMAL","notifyChannel":"SMS"}
```

Staff, after `POST /api/v1/auth/login`:

```http
POST /api/v1/counters/1/call-next
POST /api/v1/tokens/12/serve
POST /api/v1/tokens/12/complete
```

Reconnect snapshot: `GET /api/v1/services/1/queue` and `GET /api/v1/tokens/12`.

Reports: `GET /api/v1/reports/summary?orgId=1` and `GET /api/v1/reports/export?format=csv|pdf`.

Errors use one shape: `{timestamp, status, code, message, details[]}`. Token creation returns `QUEUE_FULL`, `QUEUE_CLOSED`, `OUTSIDE_WORKING_HOURS`, or `DUPLICATE_ACTIVE_TOKEN`.

## Business rules

Defaults live on the organization settings row and can be changed from the admin Rules screen.

- Queue size 100 per service.
- Call order: emergency, then an appointment whose slot has arrived, then one senior or priority token per 3 normal tokens, then everyone else by arrival.
- A called token is recalled every 60 seconds, up to 3 times, then marked as a no-show.
- One active token per phone per service. Other services are allowed at the same time.
- Token numbers reset on the organization's business date. The reset time defaults to midnight in the office timezone.
- A visitor can step out and rejoin for 10 minutes without losing their place.
- An alert goes out when 3 people are ahead, and again when the token is called.

Daily reset and the no-show sweep run as `@Scheduled` jobs inside the core API. A Redis lock makes sure only one replica runs each sweep. A Kubernetes CronJob is intentionally not used for this, because anything outside the API would become a second writer of queue state.

## Kubernetes

Manifests are Kustomize: `k8s/base`, `k8s/overlays/dev`, `k8s/overlays/prod`.

MySQL and Redis are StatefulSets with volume claims so a laptop cluster can boot the system. A real deployment should point `DB_URL` at a managed database and Redis at a managed instance, and drop those StatefulSets.

Secrets are not committed. Create `smart-queue-secrets` from `k8s/secrets.example.yaml` before applying.

```powershell
minikube start
minikube addons enable ingress
minikube addons enable metrics-server
kubectl create namespace smart-queue
kubectl -n smart-queue create secret generic smart-queue-secrets --from-literal=DB_USER=queue --from-literal=DB_PASSWORD=queue --from-literal=MYSQL_ROOT_PASSWORD=root --from-literal=JWT_SECRET=dev-only-change-this-secret-key-32b! --from-literal=TWILIO_ACCOUNT_SID= --from-literal=TWILIO_AUTH_TOKEN= --from-literal=TWILIO_FROM= --from-literal=SMTP_HOST= --from-literal=SMTP_USER= --from-literal=SMTP_PASS=
kubectl apply -k k8s/overlays/dev
```

Build images into the minikube Docker daemon (`minikube docker-env`) as `smartqueue/core-api:latest`, `smartqueue/realtime-gateway:latest`, `smartqueue/notification-service:latest`, and `smartqueue/frontend:latest`.

The ingress sends `/` to the frontend, `/api` to the core API, and `/socket.io` to the gateway with WebSocket timeouts and a sticky cookie so a reconnect lands on a gateway that already has the socket. The Redis adapter still lets any replica receive the pub/sub event and emit it locally.

`kind` works the same way: create the cluster, install ingress-nginx, load the images, then `kubectl apply -k k8s/overlays/dev`.

## Tests

```powershell
cd core-api
mvn test
cd ../realtime-gateway
npm test
cd ../notification-service
npm test
cd ../frontend
npm test
```

Unit tests cover display codes, the priority ratio, wait-time fallback, no-show timing, and opening hours. `QueueFlowTest` starts MySQL and Redis with Testcontainers and issues 200 token creates at once. The numbers must all be distinct. The unique key `(org, service, date, number)` is the safety net if Redis is rebuilt behind the database.

On Docker Desktop for Windows, Testcontainers needs the engine pipe. If it reports HTTP 400 from `docker_cli`, run `mvn test` with `DOCKER_HOST=npipe:////./pipe/docker_engine`.

## Design decisions

**Why Redis INCR.** A database counter under concurrent inserts needs a row lock or a retry loop that still has races. `INCR` on `token:{org}:{service}:{yyyyMMdd}` is atomic, so two requests cannot receive the same integer. The number is then inserted in MySQL inside a transaction. If the insert hits the unique key, the API moves the counter forward to the stored maximum and tries again. The key includes the business date, so numbering starts again after the office reset time without a nightly wipe.

**Why Redis and MySQL.** MySQL is the record that reports, audits, and restarts have to trust: who was served, how long it took, who did not show. Redis holds the live counter, the waiting-token sorted set, pub/sub, and the notification jobs. Reads that decide who is next still load the tokens from MySQL and repair the sorted set if it has drifted, so a Redis restart cannot drop someone from the line. A warmup on startup and a locked reconcile each minute rebuild the set from the database.

**Why WebSockets instead of polling.** A waiting room display and a customer's phone should change when the desk acts, not on a timer. Polling either feels late or hammers the API on every open screen. The API publishes one JSON event to `queue.events`. Each gateway replica subscribes and emits only to sockets connected to itself (`io.local`), so the Redis adapter does not deliver the same event twice. Rooms are `queue:{serviceId}`, `token:{tokenId}`, and `display:{orgId}`.

**How reconnection works.** Socket.IO reconnects with backoff. The page shows "Reconnecting…" until the socket is up. On connect the client joins its rooms again. The gateway fetches the current REST snapshot and emits it to that socket. The client also refetches the REST snapshot and then applies later events. A snapshot is the source of truth after a gap, so a missed event cannot leave the screen on an old token.
