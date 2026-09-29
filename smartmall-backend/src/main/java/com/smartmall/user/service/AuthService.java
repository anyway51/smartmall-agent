package com.smartmall.user.service;

import com.smartmall.common.exception.BusinessException;
import com.smartmall.common.exception.ResourceNotFoundException;
import com.smartmall.security.JwtService;
import com.smartmall.user.dto.AuthResponse;
import com.smartmall.user.dto.LoginRequest;
import com.smartmall.user.dto.RegisterRequest;
import com.smartmall.user.dto.UserResponse;
import com.smartmall.user.mapper.UserMapper;
import com.smartmall.user.model.UserAccount;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserMapper userMapper, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    public AuthResponse register(RegisterRequest request) {
        if (userMapper.findByUsername(request.username()).isPresent()) {
            throw usernameExists();
        }

        UserAccount user = new UserAccount();
        user.setUsername(request.username());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setDisplayName(request.displayName());
        user.setStatus("ACTIVE");
        try {
            userMapper.insert(user);
        } catch (DuplicateKeyException exception) {
            throw usernameExists();
        }
        UserAccount saved = userMapper.findById(user.getId())
                .orElseThrow(() -> new IllegalStateException("Registered user could not be loaded"));
        return createAuthResponse(saved);
    }

    public AuthResponse login(LoginRequest request) {
        UserAccount user = userMapper.findByUsername(request.username())
                .filter(candidate -> passwordEncoder.matches(request.password(), candidate.getPasswordHash()))
                .filter(candidate -> "ACTIVE".equals(candidate.getStatus()))
                .orElseThrow(() -> new BusinessException(HttpStatus.UNAUTHORIZED,
                        "INVALID_CREDENTIALS", "Username or password is incorrect"));
        return createAuthResponse(user);
    }

    public UserResponse getUser(long userId) {
        return userMapper.findById(userId)
                .map(AuthService::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User was not found"));
    }

    private AuthResponse createAuthResponse(UserAccount user) {
        return new AuthResponse("Bearer", jwtService.createToken(user.getId(), user.getUsername()),
                jwtService.getExpirationSeconds(), toResponse(user));
    }

    private static UserResponse toResponse(UserAccount user) {
        return new UserResponse(user.getId(), user.getUsername(), user.getDisplayName(),
                user.getStatus(), user.getCreatedAt());
    }

    private static BusinessException usernameExists() {
        return new BusinessException(HttpStatus.CONFLICT, "USERNAME_ALREADY_EXISTS", "Username is already registered");
    }
}
