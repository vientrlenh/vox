package com.sep.vox.interfaces.rest.dto.request.user;

import com.sep.vox.application.port.input.command.user.UpdatePreferredLanguageCommand;
import com.sep.vox.domain.model.user.PreferredLanguage;

import jakarta.validation.constraints.NotNull;

public record UpdatePreferredLanguageRequest(
    @NotNull(message = "Preferred language must not be empty")
    PreferredLanguage preferredLanguage) {

    public static UpdatePreferredLanguageCommand toCommand(UpdatePreferredLanguageRequest request) {
        return new UpdatePreferredLanguageCommand(request.preferredLanguage());
    }
}
