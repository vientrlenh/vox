package com.sep.vox.application.port.input.usecase.schooldirectory;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.command.schooldirectory.AcceptSchoolDirectoryImportCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.JsonSerializationPort;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.model.importfile.ImportSession;
import com.sep.vox.domain.model.importfile.ImportSessionStatus;
import com.sep.vox.domain.model.importfile.ImportType;
import com.sep.vox.domain.repository.ImportSessionRepository;
import com.sep.vox.domain.message.SchoolDirectoryMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;

@Service
@RequiredArgsConstructor
public class AcceptSchoolDirectoryImportUseCase
        implements IUseCase<AcceptSchoolDirectoryImportCommand, Void> {

    private static final Set<String> REQUIRED_FIELDS = Set.of(
            "code", "name", "provinceCode", "provinceName", "districtName", "address");
    private static final String SCHOOL_DIRECTORY_TYPE = "SCHOOL_DIRECTORY";

    private final ImportSessionRepository importSessionRepository;
    private final UserContextPort userContextPort;
    private final JsonSerializationPort jsonSerializationPort;

    @Override
    @Transactional
    public Void execute(AcceptSchoolDirectoryImportCommand input) {
        validateCommand(input);

        Instant now = Instant.now();
        // Throws when nobody is authenticated; the session itself is not tied to the caller.
        userContextPort.getCurrentAuthenticatedUserId();

        ImportSession session = findSession(input.importSessionId());
        validateSession(session, now);
        validateRequiredMapping(input.confirmedMapping());

        String confirmedMappingJson = jsonSerializationPort.toJson(input.confirmedMapping());
        int queued = importSessionRepository.markQueued(
                input.importSessionId(), SCHOOL_DIRECTORY_TYPE, confirmedMappingJson, now);
        if (queued == 0) {
            throw new LocalizedIllegalArgumentException(SchoolDirectoryMessages.IMPORT_SESSION_NOT_STATE_THAT_ALLOWS);
        }
        return null;
    }

    private void validateCommand(AcceptSchoolDirectoryImportCommand input) {
        if (input == null || input.importSessionId() == null) {
            throw new LocalizedIllegalArgumentException(SchoolDirectoryMessages.IMPORT_SESSION_MUST_NOT_EMPTY);
        }
        if (input.confirmedMapping() == null || input.confirmedMapping().isEmpty()) {
            throw new LocalizedIllegalArgumentException(SchoolDirectoryMessages.IMPORT_MAPPING_MUST_NOT_EMPTY);
        }
    }

    private ImportSession findSession(UUID importSessionId) {
        return importSessionRepository.findById(importSessionId)
                .orElseThrow(() -> new ResourceNotFoundException(SchoolDirectoryMessages.IMPORT_SESSION_NOT_FOUND));
    }

    private void validateSession(ImportSession session, Instant now) {
        if (session.getType() != ImportType.SCHOOL_DIRECTORY) {
            throw new LocalizedIllegalArgumentException(SchoolDirectoryMessages.IMPORT_SESSION_NOT_SCHOOL_DIRECTORY_IMPORT);
        }
        if (session.getStatus() != ImportSessionStatus.PREVIEWED) {
            throw new LocalizedIllegalArgumentException(SchoolDirectoryMessages.IMPORT_SESSION_NOT_STATE_THAT_ALLOWS_2);
        }
        if (session.getExpiresAt() != null && session.getExpiresAt().isBefore(now)) {
            session.setStatus(ImportSessionStatus.EXPIRED);
            importSessionRepository.save(session);
            throw new LocalizedIllegalArgumentException(SchoolDirectoryMessages.IMPORT_SESSION_EXPIRED);
        }
    }

    private void validateRequiredMapping(Map<String, String> confirmedMapping) {
        Set<String> mappedFields = new HashSet<String>();
        confirmedMapping.values().stream()
                .filter(Objects::nonNull)
                .map(f -> f.strip())
                .forEach(mappedFields::add);
        List<String> missingFields = REQUIRED_FIELDS.stream()
                .filter(field -> !mappedFields.contains(field))
                .toList();
        if (!missingFields.isEmpty()) {
            throw new LocalizedIllegalArgumentException(SchoolDirectoryMessages.IMPORT_MAPPING_MISSING_REQUIRED_FIELDS_0, String.join(", ", missingFields));
        }
    }
}
