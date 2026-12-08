package com.example.moviereview.service;

import com.example.moviereview.dto.ReviewRequestDTO;
import com.example.moviereview.dto.ReviewResponseDTO;
import com.example.moviereview.entity.Movie;
import com.example.moviereview.entity.Review;
import com.example.moviereview.exception.MovieNotFoundException;
import com.example.moviereview.exception.ReviewNotFoundException;
import com.example.moviereview.mapper.ReviewMapper;
import com.example.moviereview.repository.MovieRepository;
import com.example.moviereview.repository.ReviewRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ReviewService {

    private final MovieRepository movieRepository;
    private final ReviewRepository reviewRepository;
    private final ReviewMapper reviewMapper;

    public ReviewService(MovieRepository movieRepository,
                         ReviewRepository reviewRepository,
                         ReviewMapper reviewMapper) {
        this.movieRepository = movieRepository;
        this.reviewRepository = reviewRepository;
        this.reviewMapper = reviewMapper;
    }

    @Transactional(readOnly = true)
    public List<ReviewResponseDTO> getAllForMovie(Long movieId) {
        Movie movie = findMovieOrThrow(movieId);
        return reviewMapper.toResponseDTOList(movie.getReviews());
    }

    @Transactional
    public ReviewResponseDTO create(Long movieId, ReviewRequestDTO dto) {
        Movie movie = findMovieOrThrow(movieId);
        Review review = reviewMapper.toEntity(dto);
        movie.addReview(review); // helper sets BOTH sides of the relationship
        Review saved = reviewRepository.save(review);
        return reviewMapper.toResponseDTO(saved);
    }

    @Transactional
    public void delete(Long movieId, Long reviewId) {
        Movie movie = findMovieOrThrow(movieId);
        Review review = movie.getReviews().stream()
                .filter(r -> r.getId().equals(reviewId))
                .findFirst()
                .orElseThrow(() -> new ReviewNotFoundException(reviewId, movieId));
        movie.removeReview(review); // orphanRemoval = true deletes it from the DB on flush
    }

    private Movie findMovieOrThrow(Long movieId) {
        return movieRepository.findById(movieId)
                .orElseThrow(() -> new MovieNotFoundException(movieId));
    }
}
