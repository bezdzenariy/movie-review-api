# 🎬 Movie Review API — Week 12 Individual Project

A REST API where users can add movies and write reviews with ratings (1–5).
Built with **Spring Boot 3.4**, **Spring Data JPA**, **PostgreSQL**, **MapStruct** and **Lombok**.

## Quick start

```bash
# 1. Make sure PostgreSQL is running and the database exists
#    (role sclog / password sclog, db movie_review_db — or edit application.properties)
sudo -u postgres psql -c "CREATE ROLE sclog LOGIN PASSWORD 'sclog'" \
                      -c "CREATE DATABASE movie_review_db OWNER sclog"

# 2. Run the app
mvn spring-boot:run
```

The API starts on `http://localhost:8080`. Tables are created automatically
(`spring.jpa.hibernate.ddl-auto=update`), and on the **first start** the database
is seeded with 8 sample movies (`DataSeeder`).

**Interactive docs (Swagger UI):** http://localhost:8080/swagger-ui/index.html —
every endpoint with a "Try it out" button, request/response schemas included.

## Run with Docker (app + PostgreSQL in one command)

```bash
cp .env.example .env       # first time only: set DB_PASSWORD inside
docker compose up --build  # builds the image, starts postgres + app
```

API on http://localhost:8080, same as above. Stop with `Ctrl+C`;
remove everything including the DB volume: `docker compose down -v`.

Secrets: `application.properties` contains no password — only `${DB_PASSWORD}`,
resolved from the environment (Docker/CI) or from the gitignored
`application-local.properties` (plain `mvn spring-boot:run`).

## CI

`.github/workflows/ci.yml` runs on every push/PR: builds the JAR and a Docker
image tagged with the build number (`github.run_number`) — visible under the
repo's **Actions** tab on GitHub.

## Endpoints

| Method | Path | Description | Success |
|---|---|---|---|
| GET | `/movies?page=0&size=10` | Paginated list of movies (`Page<T>`) | 200 |
| GET | `/movies/top-rated?limit=5` | Top movies by average rating (extension, `@Query`) | 200 |
| GET | `/movies/{id}` | One movie **with its reviews** | 200 |
| POST | `/movies` | Create a movie (`@Valid`) | 201 + Location |
| PATCH | `/movies/{id}` | Partial update — only non-null fields | 200 |
| DELETE | `/movies/{id}` | Delete movie (cascade deletes reviews) | 204 |
| GET | `/movies/{id}/reviews` | Reviews of one movie | 200 |
| POST | `/movies/{id}/reviews` | Add review (rating 1–5) | 201 + Location |
| DELETE | `/movies/{id}/reviews/{r}` | Delete review (orphanRemoval) | 204 |

Errors always have the same shape (global `@RestControllerAdvice`):

```json
{ "status": 404, "message": "Movie not found with id: 999", "timestamp": "..." }
```

## Try it with curl

```bash
# create movies
curl -s -X POST localhost:8080/movies -H 'Content-Type: application/json' \
  -d '{"title":"Inception","genre":"Sci-Fi","releaseYear":2010}'
curl -s -X POST localhost:8080/movies -H 'Content-Type: application/json' \
  -d '{"title":"The Matrix","genre":"Sci-Fi","releaseYear":1999}'

# add reviews (rating must be 1..5)
curl -s -X POST localhost:8080/movies/1/reviews -H 'Content-Type: application/json' \
  -d '{"rating":5,"comment":"Mind-bending","authorName":"Alice"}'
curl -s -X POST localhost:8080/movies/1/reviews -H 'Content-Type: application/json' \
  -d '{"rating":4,"comment":"Great visuals","authorName":"Bob"}'
curl -s -X POST localhost:8080/movies/2/reviews -H 'Content-Type: application/json' \
  -d '{"rating":3,"comment":"Classic but dated","authorName":"Carol"}'

# read
curl -s 'localhost:8080/movies?page=0&size=1'      # pagination
curl -s localhost:8080/movies/1                    # movie + reviews
curl -s localhost:8080/movies/top-rated            # Inception first (avg 4.5)

# partial update — only genre changes
curl -s -X PATCH localhost:8080/movies/1 -H 'Content-Type: application/json' \
  -d '{"genre":"Action"}'

# error cases
curl -s -i localhost:8080/movies/999                                   # 404
curl -s -X POST localhost:8080/movies -H 'Content-Type: application/json' -d '{}'   # 400
curl -s -X POST localhost:8080/movies/1/reviews -H 'Content-Type: application/json' \
  -d '{"rating":7,"comment":"x"}'                                      # 400 (rating max 5)

# delete a review, then a movie
curl -s -i -X DELETE localhost:8080/movies/1/reviews/1                 # 204
curl -s -i -X DELETE localhost:8080/movies/2                           # 204
```

## Project structure

```
src/main/java/com/example/moviereview/
├── MovieReviewApplication.java
├── entity/       Movie, Review                 (@OneToMany/@ManyToOne, cascade, orphanRemoval)
├── repository/   MovieRepository (@Query top-rated), ReviewRepository
├── dto/          MovieRequestDTO, MoviePatchDTO, MovieResponseDTO,
│                 ReviewRequestDTO, ReviewResponseDTO   (Lombok @Data + validation)
├── mapper/       MovieMapper, ReviewMapper     (MapStruct, componentModel = SPRING)
├── service/      MovieService, ReviewService   (@Transactional(readOnly=true) on reads)
├── controller/   MovieController, ReviewController
└── exception/    MovieNotFoundException, ReviewNotFoundException,
                  ErrorResponse, GlobalExceptionHandler (@RestControllerAdvice)
```

## Week-12 checklist

- [x] PostgreSQL + Spring Data JPA (real database, real repository)
- [x] Lombok on entities and DTOs — no manual getters/setters
- [x] Separate Request / Patch / Response DTOs — entities never exposed
- [x] MapStruct mappers — no manual `toDTO()` / `toEntity()`
- [x] `@Valid` validation on request bodies (`@NotBlank`, `@Min`, `@Max`, `@NotNull`)
- [x] Global `@ControllerAdvice` — one error shape for all endpoints
- [x] Pagination with Spring Data `Page<T>` on the list endpoint
- [x] `PATCH` for partial updates (null fields ignored via `@MappingTarget`)
- [x] Extension: `GET /movies/top-rated` with a JPQL `@Query`

## Notes / gotchas covered here

- `pom.xml`: annotation processor order **lombok → lombok-mapstruct-binding → mapstruct-processor**,
  versions declared explicitly in `<properties>` (Boot BOM doesn't apply inside
  `annotationProcessorPaths`).
- No `@Component` on mapper interfaces — `componentModel = SPRING` annotates the generated `*Impl`.
- `ReviewResponseDTO` has no `movie` field → no circular JSON.
- Read methods are `@Transactional(readOnly = true)` so MapStruct can touch the LAZY
  `reviews` collection without `LazyInitializationException`.
- `movie.addReview(...)` / `movie.removeReview(...)` keep both sides of the relation in sync;
  `orphanRemoval = true` deletes removed reviews from the DB.
