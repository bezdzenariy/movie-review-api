package com.example.moviereview.dto;

import lombok.Data;

import java.util.List;

/**
 * What the API returns for a movie.
 * Reviews are included as ReviewResponseDTO — a DTO without a `movie` field,
 * so there is no circular reference in JSON (Movie → Review → Movie → ...).
 */
@Data
public class MovieResponseDTO {

    private Long id;
    private String title;
    private String genre;
    private Integer releaseYear;

    private List<ReviewResponseDTO> reviews;
}
