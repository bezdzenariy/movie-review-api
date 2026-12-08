package com.example.moviereview.controller;

import com.example.moviereview.dto.ReviewRequestDTO;
import com.example.moviereview.dto.ReviewResponseDTO;
import com.example.moviereview.exception.ErrorResponse;
import com.example.moviereview.service.ReviewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

@Tag(name = "Reviews", description = "Nested reviews under a movie: /movies/{movieId}/reviews")
@RestController
@RequestMapping("/movies/{movieId}/reviews")
public class ReviewController {

    private final ReviewService reviewService;

    public ReviewController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    /** GET /movies/{movieId}/reviews — all reviews of one movie. */
    @Operation(summary = "List reviews of a movie")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "All reviews of the movie",
                    content = @Content(schema = @Schema(implementation = ReviewResponseDTO.class))),
            @ApiResponse(responseCode = "404", description = "Movie not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping
    public List<ReviewResponseDTO> getAllForMovie(@PathVariable Long movieId) {
        return reviewService.getAllForMovie(movieId);
    }

    /** POST /movies/{movieId}/reviews — 201 Created with a Location header. */
    @Operation(summary = "Add a review to a movie",
            description = "Rating must be between 1 and 5, comment is required. The movie relationship is set via movie.addReview(review).")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Review created; the Location header points to it",
                    content = @Content(schema = @Schema(implementation = ReviewResponseDTO.class))),
            @ApiResponse(responseCode = "400", description = "Validation failed",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Movie not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping
    public ResponseEntity<ReviewResponseDTO> addReview(@PathVariable Long movieId,
                                                       @Valid @RequestBody ReviewRequestDTO dto) {
        ReviewResponseDTO created = reviewService.create(movieId, dto);
        URI location = URI.create("/movies/" + movieId + "/reviews/" + created.getId());
        return ResponseEntity.created(location).body(created);
    }

    /** DELETE /movies/{movieId}/reviews/{reviewId} — 204 via orphanRemoval. */
    @Operation(summary = "Delete a review",
            description = "The review is unlinked via movie.removeReview(); orphanRemoval = true deletes the row from the DB.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Deleted — no content"),
            @ApiResponse(responseCode = "404", description = "Movie or review not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @DeleteMapping("/{reviewId}")
    public ResponseEntity<Void> deleteReview(@PathVariable Long movieId,
                                             @PathVariable Long reviewId) {
        reviewService.delete(movieId, reviewId);
        return ResponseEntity.noContent().build();
    }
}
