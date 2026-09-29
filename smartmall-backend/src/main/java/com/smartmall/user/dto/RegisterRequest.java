package com.smartmall.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank @Size(min = 4, max = 30)
        @Pattern(regexp = "[A-Za-z0-9_]+", message = "must contain only letters, numbers, and underscores")
        String username,
        @NotBlank @Size(min = 8, max = 64) String password,
        @NotBlank @Size(min = 2, max = 50) String displayName) {
}
