package com.example.moviereview.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** Payload for POST /movies. The client cannot set id or reviews — they don't exist here. */
@Data
public class MovieRequestDTO {

    @NotBlank(message = "Title is required")
    private String title;

    private String genre;

    @Min(value = 1888, message = "releaseYear must be 1888 or later")
    private Integer releaseYear;
}
