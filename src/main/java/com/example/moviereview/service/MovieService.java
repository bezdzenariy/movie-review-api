package com.example.moviereview.service;

import com.example.moviereview.dto.MoviePatchDTO;
import com.example.moviereview.dto.MovieRequestDTO;
import com.example.moviereview.dto.MovieResponseDTO;
import com.example.moviereview.entity.Movie;
import com.example.moviereview.exception.MovieNotFoundException;
import com.example.moviereview.mapper.MovieMapper;
import com.example.moviereview.repository.MovieRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class MovieService {

    private final MovieRepository movieRepository;
    private final MovieMapper movieMapper;

    public MovieService(MovieRepository movieRepository, MovieMapper movieMapper) {
        this.movieRepository = movieRepository;
        this.movieMapper = movieMapper;
    }

    /**
     * readOnly transaction keeps the LAZY `reviews` collection accessible while
     * MapStruct maps entity → DTO (prevents LazyInitializationException).
     */
    @Transactional(readOnly = true)
    public Page<MovieResponseDTO> getAll(Pageable pageable) {
        return movieRepository.findAll(pageable).map(movieMapper::toResponseDTO);
    }

    @Transactional(readOnly = true)
    public MovieResponseDTO getById(Long id) {
        return movieMapper.toResponseDTO(findByIdOrThrow(id));
    }

    @Transactional
    public MovieResponseDTO create(MovieRequestDTO dto) {
        Movie saved = movieRepository.save(movieMapper.toEntity(dto));
        return movieMapper.toResponseDTO(saved);
    }

    /** PATCH: only the non-null fields from the DTO are copied onto the entity. */
    @Transactional
    public MovieResponseDTO patch(Long id, MoviePatchDTO dto) {
        Movie movie = findByIdOrThrow(id);
        movieMapper.updateEntityFromDTO(dto, movie);
        return movieMapper.toResponseDTO(movieRepository.save(movie));
    }

    @Transactional
    public void delete(Long id) {
        Movie movie = findByIdOrThrow(id);
        movieRepository.delete(movie); // CascadeType.ALL removes the reviews too
    }

    @Transactional(readOnly = true)
    public List<MovieResponseDTO> getTopRated(int limit) {
        return movieRepository.findTopRated(PageRequest.of(0, limit)).stream()
                .map(movieMapper::toResponseDTO)
                .toList();
    }

    private Movie findByIdOrThrow(Long id) {
        return movieRepository.findById(id)
                .orElseThrow(() -> new MovieNotFoundException(id));
    }
}
