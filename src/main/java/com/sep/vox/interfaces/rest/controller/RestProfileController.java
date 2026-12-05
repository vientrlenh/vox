package com.sep.vox.interfaces.rest.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.sep.vox.application.port.input.usecase.user.UpdatePreferredLanguageUseCase;
import com.sep.vox.application.port.input.usecase.user.ViewProfileUseCase;
import com.sep.vox.domain.dto.UserDto;
import com.sep.vox.interfaces.rest.dto.request.user.UpdatePreferredLanguageRequest;
import com.sep.vox.interfaces.rest.dto.response.ApiResponse;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/profile")
@RequiredArgsConstructor
public class RestProfileController {

    private final ViewProfileUseCase viewProfileUseCase;
    private final UpdatePreferredLanguageUseCase updatePreferredLanguageUseCase;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<UserDto>> getProfile() {
        UserDto data = viewProfileUseCase.execute(null);
        return ResponseEntity.ok(ApiResponse.success("Profile retrieved successfully", data));
    }

    @PatchMapping("/preferred-language")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<UserDto>> updatePreferredLanguage(
            @RequestBody @Valid UpdatePreferredLanguageRequest request) {
        UserDto data = updatePreferredLanguageUseCase.execute(UpdatePreferredLanguageRequest.toCommand(request));
        return ResponseEntity.ok(ApiResponse.success("Preferred language updated successfully", data));
    }
}
