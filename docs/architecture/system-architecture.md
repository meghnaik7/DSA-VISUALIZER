# System architecture: how the two servers are connected

## The flow

```text
Frontend (React, planned)
   |  POST /api/visualizations/generate      Authorization: Bearer <user JWT>
   v
Spring Boot :8080  ---- PostgreSQL (users, artifacts/cache, learning history)
   |  POST /api/v1/ai/generate               Authorization: Bearer <SERVICE_SECRET>
   v
Node/Express :3000
   |  HTTPS                                  provider API key
   v
OpenAI or Gemini
```

The answer travels back the same way. The frontend only knows Spring; it never calls Node.
The servers are separate processes that talk **synchronous REST with JSON over HTTP**.

| Server | Responsible for |
| --- | --- |
| Spring Boot | Login (JWT), input validation, cache, database, learning history, calling Node |
| Node | Building the prompt, calling the AI, retrying, parsing and validating the AI output |

## One request, step by step

1. **`SecurityConfig` / `JwtAuthenticationFilter`** check the user's JWT. No valid token: 401.
2. **`VisualizationController`** receives the body, `@Valid` checks it against `VisualizationRequest`, and the user id is looked up from the token's email.
3. **`VisualizationService`** fills in defaults (ALGORITHM, `d3`, `java`) and computes a SHA-256 **cache key** from everything that affects the output.
4. **Cache hit:** a READY row in `algorithm_artifacts` has that key. It is returned and Node is not called.
5. **Cache miss:** **`NodeAiClient`** sends the request to Node with the `RestClient` built in `WebClientConfig`.
6. Node: **`app.ts`** → **`serviceAuthentication.ts`** (checks the shared secret) → **`aiRoutes.ts`** → **`aiController.ts`** (Zod validation) → **`aiService.ts`**.
7. `aiService.ts` runs the pipeline: `promptService` (build prompt) → `retryHandler` + `modelSelector` (call OpenAI/Gemini) → `responseParser` (text to JSON) → `responseValidator` (all requested sections present) → `visualizationService` (check the script, build the page).
8. Node returns `{success, requestId, artifact, metadata}`. Jackson turns it into `NodeGenerationResponse`.
9. `VisualizationService` saves the artifact, records a learning-history entry and returns `VisualizationResponse`.

## Files that make the connection

**Spring (`backend-spring/src/main/java/com/dsavisualizer/`)**

| File | Role |
| --- | --- |
| `controller/VisualizationController.java` | Endpoint the frontend calls |
| `service/VisualizationService.java` | Orchestration: cache, Node call, save, history |
| `client/NodeAiClient.java` | The only class that calls Node; translates its errors |
| `config/WebClientConfig.java` | HTTP client: base URL, timeouts, service secret |
| `dto/node/*` | Java copies of Node's request/response JSON (the contract) |
| `dto/visualization/*` | The frontend's request/response |
| `exception/AiServiceException.java`, `GlobalExceptionHandler.java` | Consistent JSON errors |
| `config/CorsConfig.java`, `config/SecurityConfig.java` | Browser access and authentication |
| `src/main/resources/application.properties` | `app.node-ai.*` settings |

**Node (`backend-node/src/`)**

| File | Role |
| --- | --- |
| `middleware/serviceAuthentication.ts` | Accepts only callers that know `SERVICE_SECRET` |
| `schemas/aiRequestSchema.ts` | The contract on Node's side (includes `inputData`) |
| `services/ai/*` | AI pipeline |
| `services/visualization/*` | Visualization module, see below |
| `middleware/errorHandler.ts` | Error JSON that `NodeAiClient` reads |

## The visualization module

The AI writes only the algorithm-specific drawing code. We own the page and the controls around it.

| File in `services/visualization/` | Role |
| --- | --- |
| `algorithmDetector.ts` | Recognises "binary search", "BFS"... and supplies the drawing type and a default example |
| `visualizationRegistry.ts` | Allowed libraries: `d3`, `gsap`, `vanilla` (plain JavaScript) |
| `visualizationService.ts` | Prompt rules for the script; validates it and builds the page |
| `visualizationValidator.ts` | Rejects syntax errors, network access, storage and eval, without running the code |
| `visualizationBuilder.ts` | Wraps the script in an HTML page with Play, Pause, Next, Previous and speed |

**The contract with the AI:** the script defines `createVisualization({ container, input, width, height })` and returns `{ steps, render(index) }`. Because any step can be drawn by its index, our player can go forwards and backwards.

**Showing it:** `<iframe sandbox="allow-scripts" srcdoc="{html}"></iframe>`. The test page `backend-spring/src/main/resources/static/index.html` does this at http://localhost:8080/ until the real frontend exists.

**Without the AI:** `POST /api/v1/visualizations/build` on Node takes `{ library, code, inputData }` and returns the page. Spring does not use it yet.

## API

Request (only `query` is required):

```json
{
  "query": "Explain bubble sort",
  "requestType": "ALGORITHM",
  "inputData": { "array": [5, 3, 8] },
  "preferredLibrary": "d3",
  "outputLanguage": "java",
  "includeExplanation": true,
  "includePseudocode": true
}
```

Response:

```json
{
  "artifactId": 2,
  "learningHistoryId": 3,
  "cached": false,
  "artifact": {
    "approach": { "title": "...", "explanation": "..." },
    "pseudocode": "...",
    "sourceCode": { "language": "java", "code": "..." },
    "timeComplexity": { "value": "O(n^2)", "explanation": "..." },
    "spaceComplexity": { "value": "O(1)", "explanation": "..." },
    "visualizationScript": { "library": "d3", "language": "javascript", "code": "...", "html": "<!DOCTYPE html>..." }
  }
}
```

Errors are `{"success": false, "error": {"code": "...", "message": "..."}}`:

| What happened | Frontend gets |
| --- | --- |
| Missing or invalid JWT | 401 (empty body) |
| Invalid input (caught by Spring or Node) | 400 |
| Node is down, or the AI provider is rate limiting or failing | 503 |
| Node or the AI timed out | 504 |
| Bad AI key, wrong service secret, or unusable AI output | 502 |

## Running it

Needs JDK 21, Node and PostgreSQL.

1. Create the database `dsavisualizer`. If you create the tables from `database/schema.sql`, also run `database/migrations/001_allow_unlinked_artifacts.sql`.
2. Node: copy `backend-node/.env.example` to `.env`, set the AI key and `SERVICE_SECRET`, then `npm install` and `npm run dev`.
3. Spring: set the variables from `backend-spring/.env.example` in the terminal (Spring does not read `.env`), then `mvnw.cmd spring-boot:run`. `SERVICE_SECRET` must match Node's.
4. `POST /api/auth/register`, copy `accessToken`, and call `/api/visualizations/generate` with `Authorization: Bearer <accessToken>`.

## Interview questions

**Why two servers?** Different jobs. Spring is strong at security, transactions and relational data. AI calls are slow I/O, which suits Node's event loop, and prompts change often. They can be deployed and scaled separately. The cost is a network hop and a contract to keep in sync.

**Is this microservices?** It is a small service-oriented design: Spring is the main backend and gateway, Node a specialised internal service. Node has no database, so it is stateless.

**How do they communicate?** Synchronous REST/JSON. Spring uses `RestClient`, Spring's modern blocking HTTP client and the successor to `RestTemplate`.

**Why not WebClient?** It belongs to the reactive stack (WebFlux). This application is Spring MVC with blocking JPA, so it would add a dependency without a benefit. (The file is called `WebClientConfig`, but it creates a `RestClient`.)

**Why doesn't the frontend call Node directly?** It would bypass login, cache and history, and anyone could spend our AI credits.

**How does Node trust Spring?** A shared secret in the `Authorization` header, stored in both servers' environment. It is separate from the user's JWT: the JWT identifies the *user* to Spring, the secret identifies *Spring* to Node. In production, Node should also sit on a private network. If the secret is empty the check is off, which is for development only.

**What if Node is down?** `NodeAiClient` turns the connection failure into a 503. Login, history and cached visualizations keep working.

**How did you choose timeouts?** Node allows 3 attempts of 30 s plus backoff, about 92 s. Spring waits 100 s, so Node gives up first and Spring gets a meaningful error. Connecting has its own 3 s limit, so a dead server is noticed quickly.

**Why doesn't Spring retry?** Node already does. Retrying in both layers multiplies calls: 3 × 3 = 9 AI calls for one click.

**How does the cache work?** The key is a SHA-256 of request type, normalised query, input data (keys sorted), requested sections, library and language. Any user asking the same thing gets the stored result, which saves money and time. It does not match differently worded questions.

**What if two identical requests arrive together?** Both may call the AI, but `cache_key` is UNIQUE, so only one insert wins. The other catches `DataIntegrityViolationException` and uses the winner's row.

**Why is `VisualizationService` not `@Transactional`?** A transaction would hold a database connection during a call that can take over a minute, and a few users could exhaust the pool. Each database step has its own short transaction.

**Why JSONB?** Visualization payloads differ per algorithm. The full artifact is stored in `visualization_spec`; common fields also have normal columns for querying.

**How do you trace a request across servers?** Spring creates a UUID `requestId`, sends it in the body and the `X-Request-Id` header, and both servers log it.

**How do you handle bad AI output?** Node parses it, validates it with Zod and checks every requested section exists. Otherwise it returns 502 and nothing is cached.

**Is running AI-generated JavaScript safe?** Not directly. It runs in an `<iframe sandbox="allow-scripts">`, so it cannot reach our page or the JWT, and the page's Content-Security-Policy blocks network requests. The validator is only an early check, not the security boundary.

**What would you improve?** Asynchronous jobs (queue plus polling or SSE) instead of a long HTTP request, a circuit breaker, enforcing each plan's `max_ai_requests`, and the prompt version in the cache key so that prompt changes invalidate old entries.
