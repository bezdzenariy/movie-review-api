package com.example.moviereview.dto;

import lombok.Data;

/**
 * No `movie` field on purpose — this is how the circular reference
 * in JSON is broken at the DTO level (instead of serializing the entity).
 */
@Data
public class ReviewResponseDTO {

    private Long id;
    private Integer rating;
    private String comment;
    private String authorName;
}
