# 🎤 Interview Q&A — Movie Review API

> Self-study sheet in English (interviews in Belgian tech companies are in English).
> How to use: read a question, say your answer OUT LOUD, then compare with the model
> answer below. Part 1 is about this exact project (what an interviewer would ask while
> looking at your repo). Part 2 is the classic junior Java backend interview material.

---

## Part 0. The 60-second pitch

**Q: "Tell me about your last project."**

> "I built a Movie Review API — a Spring Boot 3 REST service on PostgreSQL where users
> manage movies and leave reviews with ratings from 1 to 5. Movie and Review are connected
> with a bidirectional one-to-many JPA relationship with cascade delete and orphan removal.
> Entities never leave the service layer: the API exchanges Lombok DTOs mapped with
> MapStruct, input is validated with Bean Validation, all errors are normalized by a global
> @RestControllerAdvice, and list endpoints return Spring Data `Page`. Partial updates are
> done with PATCH. Beyond the required features I added a JPQL top-rated aggregation query,
> an idempotent data seeder, auto-generated OpenAPI documentation with Swagger UI, a Docker
> image with docker-compose, and a GitHub Actions CI pipeline. I verified everything
> end-to-end with curl — happy paths, validation errors and 404s."

---

## Part 1. Questions about THIS project

**1. Why do you use DTOs instead of returning entities directly?**
Three reasons. Security: entities may contain internal fields that must not leak. JSON
cycles: a bidirectional relationship (Movie ↔ Review) serializes infinitely. Contract
control: DTOs let me shape the API independently of the DB schema and put validation
annotations exactly where client input arrives.

**2. What is MapStruct and why did you choose it over manual mapping or ModelMapper?**
MapStruct is a compile-time code generator: I declare a `@Mapper` interface, it generates
plain Java mapping code before compilation. Unlike ModelMapper (runtime reflection) it is
type-safe, fast, and a missing field becomes a compile warning instead of a silent null.
Unlike manual `toDTO()` methods it removes boilerplate and forgotten fields.

**3. What was tricky about combining Lombok and MapStruct?**
Both are annotation processors. MapStruct generates code that calls getters/setters Lombok
creates — so in `annotationProcessorPaths` Lombok must come FIRST, then
`lombok-mapstruct-binding` (the bridge), then `mapstruct-processor`. Also, versions inside
`annotationProcessorPaths` must be declared explicitly in `<properties>` because the Spring
Boot BOM does not apply there. Symptom of getting it wrong: "required a bean of type
MovieMapper that could not be found" — the `*Impl` was never generated.

**4. Why shouldn't you put @Component on the mapper interface?**
`componentModel = SPRING` already annotates the generated `MovieMapperImpl` with
`@Component`. Annotating the interface makes Spring try to register the interface itself —
duplicate/failed bean definitions.

**5. How are Movie and Review related? Which side owns the relationship?**
`@OneToMany(mappedBy = "movie", cascade = CascadeType.ALL, orphanRemoval = true)` on Movie,
`@ManyToOne(fetch = LAZY)` + `@JoinColumn(name = "movie_id")` on Review. The child (Review)
OWNS the relationship because its table holds the foreign key; `mappedBy` on the parent
says "the mapping is defined by the `movie` field in Review".

**6. What is the difference between CascadeType.ALL and orphanRemoval?**
Cascade propagates lifecycle OPERATIONS from parent to children (persist the movie → persist
its reviews; delete the movie → delete its reviews). orphanRemoval is about DISCONNECTION:
if I remove a review from the collection (it becomes an "orphan"), Hibernate deletes its row
on flush even though nobody called delete on it directly.

**7. What is LazyInitializationException and how did you handle it?**
Reviews are fetched LAZY. If MapStruct touches `movie.getReviews()` outside an open
Hibernate session, it throws LazyInitializationException. My read methods are annotated
`@Transactional(readOnly = true)`, so mapping to DTO happens inside the transaction while
the session is alive. Alternatives are fetch join or `@EntityGraph` — with pagination they
have their own trade-offs.

**8. How does your PATCH endpoint work internally?**
The client sends a `MoviePatchDTO` where every field is nullable. The mapper method uses
`@MappingTarget` plus
`@BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)`,
so null fields are skipped and only the fields the client actually sent overwrite the
entity. Then I save and return the response DTO.

**9. How do you handle errors and exceptions?**
Custom exceptions (`MovieNotFoundException`, `ReviewNotFoundException`) are thrown from
`orElseThrow` in the service. A global `@RestControllerAdvice` catches them and returns a
uniform body `{status, message, timestamp}`: 404 for not-found, 400 for
`MethodArgumentNotValidException` (that's what `@Valid` throws) with a per-field message
list, 500 for anything unexpected. This is a cross-cutting concern — defined once, applied
to all controllers.

**10. How does pagination work in your API?**
`GET /movies?page=0&size=10` builds a `PageRequest`; `repository.findAll(pageable)` returns
`Page<Movie>` which I `.map()` to `Page<MovieResponseDTO>`. The client receives content plus
metadata: totalElements, totalPages, first/last flags. It's real DB-level pagination
(LIMIT/OFFSET), not `subList()` in memory. Pages are zero-based — a classic off-by-one trap.

**11. Explain your top-rated query.**
`SELECT m FROM Movie m LEFT JOIN m.reviews r GROUP BY m.id ORDER BY AVG(r.rating) DESC
NULLS LAST`. LEFT JOIN keeps movies without reviews (their AVG is NULL). GROUP BY collapses
the joined rows back to one movie. NULLS LAST matters because in Postgres NULL sorts as the
largest value and would appear FIRST in a DESC order — I want unreviewed movies at the end.
A `Pageable` parameter limits the result (top 5 by default).

**12. Why does POST return 201 with a Location header, and DELETE return 204?**
HTTP semantics: 201 Created means "a new resource exists" and the Location header tells the
client where (`/movies/1`). DELETE succeeded and there is nothing to return — 204 No
Content. I build these with `ResponseEntity.created(uri)` and `ResponseEntity.noContent()`.

**13. How do you prevent circular references in JSON?**
At the DTO level: `ReviewResponseDTO` simply has no `movie` field. The entity also has
`@JsonManagedReference`/`@JsonBackReference` as a safety net, but the real answer is "we
never serialize entities".

**14. What does the DataSeeder do and why a CommandLineRunner instead of data.sql?**
On startup it inserts 8 sample movies with reviews — but only when `count() == 0`, so
restarts never duplicate data (idempotent seeding). `data.sql` runs BEFORE Hibernate
creates the schema, which needs workarounds; a CommandLineRunner runs after the context is
ready and uses the repository, so cascade and the `addReview()` helper work like in real code.

**15. Why did you add Swagger/springdoc?**
Auto-generated OpenAPI documentation is the industry-standard contract between backend and
consumers (frontend, QA, other teams). springdoc generates it from the code, so it never
goes stale like a handwritten README, and the Swagger UI lets anyone try endpoints without
curl. I annotated controllers with `@Operation`/`@ApiResponse` so the docs show real status
codes (201/204/400/404) instead of a flat 200.

**16. How are secrets managed in the project?**
`application.properties` contains no real password — only a `${DB_PASSWORD}` placeholder
with no default, so the app fails fast if nobody provides one. Locally the value comes from
`application-local.properties` (gitignored, activated via `spring.profiles.active=local`);
in Docker/CI it comes from environment variables (`.env` file for compose, GitHub Secrets
for Actions). The same code runs in every environment — only the source of the secret
changes. `.dockerignore` also excludes the local file so it can never leak into the image.

**17. How is the project deployed / built in CI?**
The Dockerfile is multi-stage: a Maven+JDK stage builds the fat JAR (dependencies are
cached in a separate layer), then only the JAR is copied into a slim JRE image — small
attack surface, small size. `docker-compose.yml` runs app + PostgreSQL with a healthcheck
gating startup. GitHub Actions builds the JAR and a Docker image tagged with the build
number (`github.run_number`) on every push — the same "build once, promote by number" idea
as in production pipelines.

**18. What are the weak points of this project? What would you improve?**
(Interviewers LOVE this question — answer honestly.)
- No automated tests — I'd add `@SpringBootTest` + MockMvc for controllers and unit tests
  for services; CI currently only builds.
- N+1 selects on the movie list (each movie loads its reviews separately). Fixable with
  `@EntityGraph`, but with pagination Hibernate then paginates in memory — a trade-off I'd
  measure first.
- `ddl-auto=update` is fine for studying; production needs versioned migrations (Flyway).
- No PUT, no search/filter parameters, no security (the API is open), no sorting options.

**19. What was the hardest bug you faced?**
Good story: "The app started but failed with *required a bean of type MovieMapper*. The
interface looked perfect. It turned out MapStruct never generated the implementation class
because the annotation processors ran in the wrong order in the pom — MapStruct before
Lombok — so it saw classes without getters. I checked `target/generated-sources`, found it
empty, reordered the processors and added the lombok-mapstruct-binding, and it worked."
(Structure: symptom → investigation → root cause → fix → what you learned.)

---

## Part 2. Classic junior Java backend interview questions

### Java core

**20. Difference between `==` and `.equals()`?**
`==` compares references (are they the same object; for primitives — the same value).
`.equals()` compares content, if the class overrides it (String, Integer, records do).
Contract: if `a.equals(b)` then `a.hashCode() == b.hashCode()` — that's why you override
both together (objects as HashMap keys).

**21. Checked vs unchecked exceptions?**
Checked (extend `Exception`) must be caught or declared with `throws` — compiler enforces it
(IOException). Unchecked (extend `RuntimeException`) don't — programming errors
(NullPointerException, IllegalArgumentException). Spring mostly uses unchecked; my
`MovieNotFoundException` extends RuntimeException so services don't declare `throws`.

**22. What is a record?**
A compact immutable data class: `record ErrorResponse(int status, String message,
LocalDateTime timestamp)` auto-generates constructor, accessors, equals/hashCode/toString.
Perfect for DTO-like values — I use it for the error body.

**23. ArrayList vs LinkedList? How does HashMap work internally?**
ArrayList — dynamic array: O(1) random access, O(n) insert in the middle. LinkedList —
nodes: O(1) insert at known position, O(n) access; rarely needed. HashMap — array of
buckets: `hash(key)` picks a bucket, collisions form a list, and since Java 8 long buckets
become balanced trees (O(log n)). Average get/put is O(1).

**24. What is Optional?**
A container that forces you to handle "no value" explicitly instead of returning null.
My services: `repository.findById(id).orElseThrow(() -> new MovieNotFoundException(id))` —
missing entity becomes a clean 404, never an NPE.

**25. Interface vs abstract class?**
Interface — a contract of behavior, multiple implementation, no state (fields are
constants). Abstract class — shared state + partial implementation, single inheritance.
My repositories are interfaces (Spring Data implements them at runtime); mappers are
interfaces too (MapStruct generates the impl).

**26. What are streams? An example from your project?**
Declarative pipeline over collections: filter → map → collect. In `ReviewService.delete`:
`movie.getReviews().stream().filter(r -> r.getId().equals(reviewId)).findFirst()
.orElseThrow(...)` — find the review or produce a 404.

**27. Why are Strings immutable?**
Security (a validated path/URL can't change afterwards), safe sharing, string-pool memory
reuse, and stable hashCode (keys in maps). Concatenation in loops should use StringBuilder.

### Spring

**28. What is Dependency Injection / Inversion of Control?**
Objects don't create their dependencies (`new MovieService(...)`) — the Spring container
creates beans and injects them. Constructor injection (what I use) makes dependencies
explicit, allows `final` fields, and makes the class testable without Spring.

**29. What does @SpringBootApplication do?**
It's three annotations: `@SpringBootConfiguration` (this is config), `@EnableAutoConfiguration`
(setup based on classpath — sees PostgreSQL driver + JPA, configures DataSource and
EntityManager), `@ComponentScan` (finds `@Component/@Service/@RestController` in this package
and below — that's why the main class lives at the root package).

**30. @Component vs @Bean?**
`@Component` (and `@Service`, `@RestController`, `@Repository`) marks a CLASS for
component scanning. `@Bean` marks a METHOD inside `@Configuration` whose return value
becomes a bean — used for third-party objects you can't annotate, like my
`CommandLineRunner` seeder and the OpenAPI info bean.

**31. How does @Transactional work? What does readOnly = true give?**
Spring wraps the bean in a proxy: on method entry the proxy opens a transaction (or joins
an existing one), on normal exit commits, on unchecked exception rolls back. `readOnly =
true` hints Hibernate to skip dirty checking (flush) — faster reads, and it keeps the
session open so LAZY collections work during DTO mapping. Classic pitfall: calling a
`@Transactional` method from another method of the SAME class bypasses the proxy — no
transaction.

**32. @RestController vs @Controller?**
`@Controller` returns view names (templates); `@RestController` = `@Controller` +
`@ResponseBody` on everything — return values are serialized to JSON by Jackson.

**33. What happens between an HTTP request and response in Spring Boot?**
Tomcat receives it → `DispatcherServlet` (front controller) → `HandlerMapping` finds the
controller method by URL/method → argument resolvers bind `@PathVariable`, `@RequestParam`,
`@RequestBody` (Jackson deserializes; `@Valid` runs here) → the method executes (through the
transactional proxy) → return value is serialized to JSON → response with the status code.
Exceptions get intercepted by `@RestControllerAdvice` along the way.

**34. What does @Valid do?**
Triggers Bean Validation on the bound object: constraints (`@NotBlank`, `@Min(1)`,
`@Max(5)`, `@Email`) are checked before the controller body runs. On failure Spring throws
`MethodArgumentNotValidException` → my advice turns it into 400 with field details. Without
`@Valid` the annotations are simply ignored.

### JPA / Hibernate

**35. JPA vs Hibernate?**
JPA is the SPECIFICATION (interfaces, annotations like `@Entity`); Hibernate is the most
popular IMPLEMENTATION (the engine that generates SQL). Spring Data JPA is a third layer —
repository abstractions on top, so `findAll(Pageable)` is written for you.

**36. Entity lifecycle states?**
Transient (new object, not in DB) → Managed (attached to a persistence context; changes are
auto-flushed) → Detached (context closed; changes are NOT tracked) → Removed (scheduled for
delete). `save()` persists or merges; inside a transaction I often don't even call save on
a managed entity — dirty checking does it.

**37. What is the N+1 problem?**
One query loads N parents, then one query PER parent loads its children — 1 + N queries.
My paginated movie list has it (each movie's reviews load separately). Fixes: JOIN FETCH,
`@EntityGraph`, or batch fetching (`@BatchSize`) — each with trade-offs against pagination.

**38. JPQL vs native SQL?**
JPQL (`SELECT m FROM Movie m`) operates on ENTITIES and fields, is portable across DBs, and
supports fetch joins. Native (`@Query(nativeQuery = true)`) is raw SQL — full DB power
(window functions etc.), zero portability. My top-rated query is JPQL.

**39. What does ddl-auto=update do? Why not in production?**
Hibernate diffs entities against the schema at startup and creates/alters tables. In
production it's uncontrolled (can add/rename columns unexpectedly, never deletes cleanly,
no versioning, no rollback) — real projects use Flyway/Liquibase migrations reviewed in
the same PR as the code.

### REST / HTTP

**40. What makes an API RESTful?**
Resources identified by URIs (`/movies/1`), standard HTTP verbs as operations, stateless
requests, meaningful status codes, and (practically) JSON representation with hypermedia
hints like the Location header.

**41. Which HTTP methods are idempotent?**
GET, PUT, DELETE (and HEAD/OPTIONS): repeating the same call N times has the same effect as
one. POST is NOT (N calls create N resources). PATCH is formally not guaranteed idempotent,
though mine is (applying the same non-null fields twice changes nothing).

**42. Know your status codes.**
200 OK · 201 Created (+Location) · 204 No Content · 400 Bad Request (validation) ·
401 Unauthorized (not authenticated) · 403 Forbidden (authenticated, not allowed) ·
404 Not Found · 409 Conflict (duplicate) · 422 Unprocessable Entity · 500 Internal Server
Error · 503 Service Unavailable. 4xx = client's fault, 5xx = server's fault.

**43. PUT vs PATCH?**
PUT replaces the WHOLE resource (fields you omit get reset); PATCH applies a PARTIAL update.
That's why I have a separate all-nullable `MoviePatchDTO` and ignore-null mapping strategy.

### Databases

**44. What is ACID?**
Atomicity (all or nothing), Consistency (constraints hold), Isolation (concurrent
transactions don't see each other's half-results), Durability (committed = survived crash).
PostgreSQL guarantees all four; isolation levels (read committed by default) tune what
concurrent transactions can observe.

**45. Primary key vs foreign key? What is an index?**
PK uniquely identifies a row (my `id`, generated IDENTITY). FK references another table's
PK (`reviews.movie_id → movies.id`) and enforces referential integrity. An index is a
sorted structure (B-tree) that turns full-table scans into fast lookups — FK columns and
searched columns are the usual candidates.

**46. Types of JOIN?**
INNER (only matching rows), LEFT (all left rows + matches or NULL), RIGHT (mirror), FULL
(both), CROSS (cartesian). My top-rated uses LEFT JOIN specifically to keep movies with
zero reviews in the result.

### DevOps & deployment

**47. Why is the Dockerfile multi-stage?**
Stage 1 has the full JDK + Maven and builds the JAR; stage 2 is a slim JRE that only
receives the final JAR. Result: the shipped image has no compiler and no build tools —
smaller size, smaller attack surface. Copying `pom.xml` and downloading dependencies as a
separate layer means Docker's layer cache skips re-downloading them unless the pom changes.

**48. Why disable CSRF for this kind of API, and when must it be enabled?**
CSRF abuses cookies: browsers attach cookies automatically, so a malicious site can forge
requests. With `Authorization: Bearer` header auth the browser attaches nothing
automatically → CSRF is impossible → disable it for stateless APIs. Cookie/session-based
apps MUST keep CSRF protection (synchronizer token, SameSite cookies, or double-submit).

**49. How does JWT authentication work, in order?**
Login → server signs a token (header.payload.signature, HMAC with a server secret) →
client stores it and sends `Authorization: Bearer <token>` on every request → a filter
validates signature + expiration, loads the user into the SecurityContext → route rules
decide access. Stateless: the server stores no session. Access tokens live minutes;
a long-lived refresh token mints new access tokens (`POST /auth/refresh`).

**50. What does CI do for this repo, and what is "build once, promote"?**
On every push GitHub Actions compiles, packages the JAR and builds a Docker image tagged
with the build number. The same numbered image can then be deployed to QA and, after
testing, promoted to UAT/production — environments differ only by configuration, never by
rebuilt code, so what was tested is exactly what ships.

### Testing & workflow

**51. Unit vs integration tests? How would you test this API?**
Unit — one class in isolation, dependencies mocked (Mockito): service logic, mapper
behavior. Integration — real context/DB: `@SpringBootTest` + MockMvc to call endpoints and
assert status/JSON, or Testcontainers with real PostgreSQL. I'd cover: create → 201,
invalid rating → 400, missing movie → 404, PATCH keeps untouched fields, cascade delete.

**52. How do you debug a failing request?**
Read the actual response body and status first; check server logs (I run `show-sql=true` to
see generated SQL); reproduce minimally with curl/Swagger; if it's a 500 — read the stack
trace top-down to the first line in MY code; form a hypothesis, fix, re-test. For "bean not
found" type errors — check `target/generated-sources` and configuration, not business code.

---

## Questions YOU can ask the interviewer

- What does code review look like on the team?
- How is the balance between feature work and tech debt / tests?
- What would a successful first 3 months look like in this role?
- What's the stack around this service — CI/CD, environments, monitoring?
