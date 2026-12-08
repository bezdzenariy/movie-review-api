package com.example.moviereview.repository;

import com.example.moviereview.entity.Movie;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface MovieRepository extends JpaRepository<Movie, Long> {

    /**
     * Extension: movies ordered by average review rating (highest first).
     * Movies without reviews come last (AVG is NULL for them).
     * The Pageable argument is used to limit the result (e.g. top 5).
     */
    @Query("""
            SELECT m FROM Movie m
            LEFT JOIN m.reviews r
            GROUP BY m.id
            ORDER BY AVG(r.rating) DESC NULLS LAST
            """)
    List<Movie> findTopRated(Pageable pageable);
}
