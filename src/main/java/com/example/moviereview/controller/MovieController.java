package com.example.moviereview.controller;

import com.example.moviereview.dto.MoviePatchDTO;
import com.example.moviereview.dto.MovieRequestDTO;
import com.example.moviereview.dto.MovieResponseDTO;
import com.example.moviereview.exception.ErrorResponse;
import com.example.moviereview.service.MovieService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

@Tag(name = "Movies", description = "Create, read, update and delete movies")
@RestController
@RequestMapping("/movies")
public class MovieController {

    private final MovieService movieService;

    public MovieController(MovieService movieService) {
        this.movieService = movieService;
    }

    /** GET /movies?page=0&size=10 — paginated list (Spring Data Page<T>). */
    @Operation(summary = "List movies (paginated)",
            description = "Returns a Spring Data `Page` of movies with their reviews. `page` is 0-based.")
    @GetMapping
    public Page<MovieResponseDTO> getAll(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return movieService.getAll(PageRequest.of(page, size, Sort.by("id")));
    }

    /** GET /movies/top-rated?limit=5 — extension: by average review rating. */
    @Operation(summary = "Top movies by average rating",
            description = "Ordered by AVG(review rating) DESC; movies without reviews come last (NULLS LAST). Default limit is 5.")
    @GetMapping("/top-rated")
    public List<MovieResponseDTO> getTopRated(@RequestParam(defaultValue = "5") int limit) {
        return movieService.getTopRated(limit);
    }

    /** GET /movies/{id} — movie with its reviews. */
    @Operation(summary = "Get a movie by id", description = "Returns one movie including all its reviews.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The movie",
                    content = @Content(schema = @Schema(implementation = MovieResponseDTO.class))),
            @ApiResponse(responseCode = "404", description = "Movie not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/{id}")
    public MovieResponseDTO getById(@PathVariable Long id) {
        return movieService.getById(id);
    }

    /** POST /movies — 201 Created with a Location header. */
    @Operation(summary = "Create a movie", description = "Adds a new movie. `title` is required, `releaseYear` must be >= 1888.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Movie created; the Location header points to it",
                    content = @Content(schema = @Schema(implementation = MovieResponseDTO.class))),
            @ApiResponse(responseCode = "400", description = "Validation failed",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping
    public ResponseEntity<MovieResponseDTO> create(@Valid @RequestBody MovieRequestDTO dto) {
        MovieResponseDTO created = movieService.create(dto);
        URI location = URI.create("/movies/" + created.getId());
        return ResponseEntity.created(location).body(created);
    }

    /** PATCH /movies/{id} — partial update: only non-null DTO fields are applied. */
    @Operation(summary = "Partially update a movie",
            description = "Only the non-null fields of the body are applied (NullValuePropertyMappingStrategy.IGNORE in the MapStruct mapper).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Updated movie",
                    content = @Content(schema = @Schema(implementation = MovieResponseDTO.class))),
            @ApiResponse(responseCode = "400", description = "Validation failed",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Movie not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PatchMapping("/{id}")
    public MovieResponseDTO patch(@PathVariable Long id,
                                  @Valid @RequestBody MoviePatchDTO dto) {
        return movieService.patch(id, dto);
    }

    /** DELETE /movies/{id} — 204 No Content; cascade deletes the reviews too. */
    @Operation(summary = "Delete a movie",
            description = "Deletes the movie; all its reviews are removed via CascadeType.ALL.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Deleted — no content"),
            @ApiResponse(responseCode = "404", description = "Movie not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        movieService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
