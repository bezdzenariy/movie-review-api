package com.example.moviereview.mapper;

import com.example.moviereview.dto.MoviePatchDTO;
import com.example.moviereview.dto.MovieRequestDTO;
import com.example.moviereview.dto.MovieResponseDTO;
import com.example.moviereview.entity.Movie;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

/**
 * `uses = ReviewMapper.class` — MapStruct uses ReviewMapper to convert the nested
 * List<Review> into List<ReviewResponseDTO> inside toResponseDTO.
 */
@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, uses = ReviewMapper.class)
public interface MovieMapper {

    MovieResponseDTO toResponseDTO(Movie movie);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "reviews", ignore = true)
    Movie toEntity(MovieRequestDTO dto);

    /**
     * PATCH: null fields in the DTO leave the entity untouched
     * (NullValuePropertyMappingStrategy.IGNORE), so only the fields the client
     * actually sent are updated.
     */
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "reviews", ignore = true)
    void updateEntityFromDTO(MoviePatchDTO dto, @MappingTarget Movie movie);
}
