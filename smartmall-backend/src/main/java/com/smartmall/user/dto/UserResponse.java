package com.smartmall.user.dto;

import java.time.LocalDateTime;

public record UserResponse(long id, String username, String displayName, String status,
                           LocalDateTime createdAt) {
}
