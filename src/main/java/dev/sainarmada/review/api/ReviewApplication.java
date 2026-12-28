package dev.sainarmada.review.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import dev.sainarmada.review.core.ReviewEngine;

@SpringBootApplication
public class ReviewApplication {
    public static void main(String[] args) { SpringApplication.run(ReviewApplication.class,args); }
    @Bean ReviewEngine reviewEngine() { return new ReviewEngine(); }
}
