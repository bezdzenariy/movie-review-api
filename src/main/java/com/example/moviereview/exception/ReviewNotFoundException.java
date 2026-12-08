package com.example.moviereview.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.NOT_FOUND)
public class ReviewNotFoundException extends RuntimeException {

    public ReviewNotFoundException(Long reviewId, Long movieId) {
        super("Review not found with id: " + reviewId + " for movie id: " + movieId);
    }
}
