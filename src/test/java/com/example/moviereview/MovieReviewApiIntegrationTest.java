package com.example.moviereview;

import com.example.moviereview.repository.MovieRepository;
import com.example.moviereview.repository.ReviewRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.matchesPattern;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * INTEGRATION tests: the full Spring context runs against a REAL PostgreSQL
 * inside a Docker container (Testcontainers starts it once per class and
 * removes it afterwards). @ServiceConnection makes Boot pick up the container's
 * url/username/password automatically — no test properties needed.
 *
 * Requests go through MockMvc: the whole HTTP layer works for real
 * (routing, Jackson, @Valid, @RestControllerAdvice) without opening a network port.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class MovieReviewApiIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private MovieRepository movieRepository;
    @Autowired private ReviewRepository reviewRepository;

    @BeforeEach
    void cleanDatabase() {
        // The DataSeeder fills the DB when the context starts; every test wants
        // a clean slate. NOTE: deleteAll does NOT reset the IDENTITY sequence,
        // so tests never assert concrete ids — they extract ids from responses.
        reviewRepository.deleteAll();
        movieRepository.deleteAll();
    }

    // ---------- helpers ----------

    private long createMovie(String title) throws Exception {
        String body = mockMvc.perform(post("/movies")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"%s\",\"genre\":\"Drama\",\"releaseYear\":2000}".formatted(title)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("id").asLong();
    }

    private long addReview(long movieId, int rating) throws Exception {
        String body = mockMvc.perform(post("/movies/%d/reviews".formatted(movieId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":%d,\"comment\":\"test comment %d\",\"authorName\":\"Tester\"}"
                                .formatted(rating, rating)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("id").asLong();
    }

    // ---------- happy paths ----------

    @Test
    void createMovie_returns201WithLocation_andMovieIsReadable() throws Exception {
        mockMvc.perform(post("/movies")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Inception\",\"genre\":\"Sci-Fi\",\"releaseYear\":2010}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", matchesPattern("/movies/\\d+")))
                .andExpect(jsonPath("$.title").value("Inception"))
                .andExpect(jsonPath("$.reviews", empty()));

        long id = createMovie("Second Movie");
        mockMvc.perform(get("/movies/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Second Movie"));
    }

    @Test
    void reviews_nestIntoMovie_andResponseHasNoCircularReference() throws Exception {
        long movieId = createMovie("Movie With Reviews");
        addReview(movieId, 5);
        addReview(movieId, 4);

        mockMvc.perform(get("/movies/" + movieId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviews.length()").value(2))
                .andExpect(jsonPath("$.reviews[0].rating").value(5));

        // ReviewResponseDTO deliberately has no `movie` field — no JSON cycles
        mockMvc.perform(get("/movies/%d/reviews".formatted(movieId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].movie").doesNotExist());
    }

    @Test
    void patch_updatesOnlyProvidedFields() throws Exception {
        long id = createMovie("Old Title");

        mockMvc.perform(patch("/movies/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"genre\":\"Action\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.genre").value("Action"))
                .andExpect(jsonPath("$.title").value("Old Title"))    // untouched
                .andExpect(jsonPath("$.releaseYear").value(2000));    // untouched
    }

    @Test
    void deleteReview_orphanRemovalDeletesTheRow() throws Exception {
        long movieId = createMovie("M");
        long reviewId = addReview(movieId, 3);

        mockMvc.perform(delete("/movies/%d/reviews/%d".formatted(movieId, reviewId)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/movies/" + movieId))
                .andExpect(jsonPath("$.reviews", empty()));
        assertEquals(0, reviewRepository.count()); // the row is physically gone
    }

    @Test
    void deleteMovie_cascadesToReviews() throws Exception {
        long movieId = createMovie("Doomed");
        addReview(movieId, 5);
        addReview(movieId, 1);

        mockMvc.perform(delete("/movies/" + movieId))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/movies/" + movieId))
                .andExpect(status().isNotFound());
        assertEquals(0, reviewRepository.count()); // CascadeType.ALL removed the reviews
    }

    @Test
    void pagination_returnsContentAndMetadata() throws Exception {
        createMovie("A");
        createMovie("B");
        createMovie("C");

        mockMvc.perform(get("/movies?page=0&size=2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.number").value(0))
                .andExpect(jsonPath("$.last").value(false));

        mockMvc.perform(get("/movies?page=1&size=2"))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.last").value(true));
    }

    @Test
    void topRated_ordersByAverageRating_nullsLast() throws Exception {
        long best = createMovie("Best");   // avg 5.0
        addReview(best, 5);
        long mid = createMovie("Mid");     // avg 3.0
        addReview(mid, 3);
        createMovie("Unreviewed");         // AVG is NULL -> must be LAST

        mockMvc.perform(get("/movies/top-rated?limit=3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Best"))
                .andExpect(jsonPath("$[1].title").value("Mid"))
                .andExpect(jsonPath("$[2].title").value("Unreviewed"));
    }

    // ---------- error cases ----------

    @Test
    void createMovie_blankTitle_returns400WithUniformErrorBody() throws Exception {
        mockMvc.perform(post("/movies")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"genre\":\"Drama\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message", containsString("title")))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void addReview_ratingOutOfRange_returns400() throws Exception {
        long id = createMovie("M");

        mockMvc.perform(post("/movies/%d/reviews".formatted(id))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":7,\"comment\":\"too high\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("rating")));
    }

    @Test
    void missingMovie_returns404_forMovieAndForNestedReview() throws Exception {
        mockMvc.perform(get("/movies/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message", containsString("999999")));

        mockMvc.perform(post("/movies/999999/reviews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":5,\"comment\":\"x\"}"))
                .andExpect(status().isNotFound());
    }
}
