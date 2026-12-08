package com.example.moviereview.dto;

import jakarta.validation.constraints.Min;
import lombok.Data;

/**
 * Payload for PATCH /movies/{id}.
 * All fields are nullable — only the non-null ones are applied to the entity
 * (see MovieMapper.updateEntityFromDTO with NullValuePropertyMappingStrategy.IGNORE).
 */
@Data
public class MoviePatchDTO {

    private String title;

    private String genre;

    @Min(value = 1888, message = "releaseYear must be 1888 or later")
    private Integer releaseYear;
}
