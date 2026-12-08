package com.example.moviereview.config;

import com.example.moviereview.entity.Movie;
import com.example.moviereview.entity.Review;
import com.example.moviereview.repository.MovieRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Fills the database with sample movies on the FIRST start only
 * (skipped when the table is not empty, so restarts don't duplicate data).
 *
 * Why a CommandLineRunner and not data.sql: data.sql runs BEFORE Hibernate
 * creates the tables (ddl-auto), which needs an extra property to work around.
 * A runner executes after the whole context — and can use the repository,
 * so cascade + the addReview() helper work exactly like in production code.
 */
@Configuration
public class DataSeeder {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    @Bean
    CommandLineRunner seedDatabase(MovieRepository movieRepository) {
        return args -> {
            if (movieRepository.count() > 0) {
                log.info("Database already has movies — skipping seeding");
                return;
            }
            log.info("Seeding database with sample movies...");

            movieRepository.saveAll(List.of(
                    movie("The Shawshank Redemption", "Drama", 1994,
                            review(5, "The best movie ever made", "Eve"),
                            review(5, "Hope is a good thing, maybe the best of things", "Frank")),
                    movie("Inception", "Sci-Fi", 2010,
                            review(5, "Mind-bending plot and stunning visuals", "Alice"),
                            review(4, "Great visuals, confusing ending", "Bob")),
                    movie("The Godfather", "Crime", 1972,
                            review(5, "An offer you can't refuse", "Heidi"),
                            review(4, "Slow but perfect", "Ivan")),
                    movie("Parasite", "Thriller", 2019,
                            review(5, "Genre-bending social commentary", "Judy"),
                            review(4, "Unexpected turns all the way through", "Ken")),
                    movie("The Matrix", "Sci-Fi", 1999,
                            review(5, "A masterpiece that aged surprisingly well", "Carol"),
                            review(3, "Classic but dated", "Dave")),
                    movie("Pulp Fiction", "Crime", 1994,
                            review(4, "Tarantino at his peak", "Grace")),
                    movie("Interstellar", "Sci-Fi", 2014,
                            review(4, "Visually spectacular, emotionally heavy", "Leo")),
                    // No reviews on purpose: AVG(rating) is NULL for this movie,
                    // so top-rated must place it LAST (ORDER BY ... NULLS LAST)
                    movie("Spirited Away", "Animation", 2001)
            ));

            log.info("Seeded {} movies with their reviews", movieRepository.count());
        };
    }

    private static Movie movie(String title, String genre, int year, Review... reviews) {
        Movie movie = new Movie();
        movie.setTitle(title);
        movie.setGenre(genre);
        movie.setReleaseYear(year);
        for (Review review : reviews) {
            movie.addReview(review); // helper sets BOTH sides of the relationship
        }
        return movie;
    }

    private static Review review(int rating, String comment, String author) {
        Review review = new Review();
        review.setRating(rating);
        review.setComment(comment);
        review.setAuthorName(author);
        return review;
    }
}
