package com.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// profile: a steamcommunity.com profile URL, a custom URL name, or a
// 17-digit Steam ID.
public record SteamAccountRequest(
        @NotBlank(message = "Enter your Steam profile URL or Steam ID")
        @Size(max = 200, message = "That doesn't look like a Steam profile")
        String profile
) {}
