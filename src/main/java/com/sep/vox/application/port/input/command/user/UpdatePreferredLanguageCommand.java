package com.sep.vox.application.port.input.command.user;

import com.sep.vox.domain.model.user.PreferredLanguage;

/**
 * Saves the preferred language of the CALLER ONLY. It has no user id: the id always comes from
 * {@code UserContextPort}. The adapters parse and validate the language code before building this command.
 */
public record UpdatePreferredLanguageCommand(PreferredLanguage preferredLanguage) {
}
