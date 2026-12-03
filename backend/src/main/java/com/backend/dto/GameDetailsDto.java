package com.backend.dto;


import java.time.LocalDate;

public record GameDetailsDto (
    String name,
    String description,
    String headerArtworkUrl,
    LocalDate releaseDate,
    String developer,
    String publisher,
    String genres,
    String platforms,
    String price,           // "$69.99" or "Free to Play"; null if not sold
    String originalPrice,   // pre-discount price; null unless on sale
    int discountPercent
    ){
}
