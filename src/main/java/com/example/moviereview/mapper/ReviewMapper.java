package com.example.moviereview.mapper;

import com.example.moviereview.dto.ReviewRequestDTO;
import com.example.moviereview.dto.ReviewResponseDTO;
import com.example.moviereview.entity.Review;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;

import java.util.List;

/**
 * NOTE: no @Component here on purpose —
 * componentModel = SPRING already puts @Component on the generated ReviewMapperImpl.
 */
@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface ReviewMapper {

    ReviewResponseDTO toResponseDTO(Review review);

    /** MapStruct applies toResponseDTO to each element automatically. */
    List<ReviewResponseDTO> toResponseDTOList(List<Review> reviews);

    /** `movie` is set in the service via movie.addReview(review), not here. */
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "movie", ignore = true)
    Review toEntity(ReviewRequestDTO dto);
}
