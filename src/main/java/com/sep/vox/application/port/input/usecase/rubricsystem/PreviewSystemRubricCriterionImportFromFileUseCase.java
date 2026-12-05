package com.sep.vox.application.port.input.usecase.rubricsystem;

import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.exception.UnauthorizedException;
import com.sep.vox.application.port.input.command.rubricsystem.PreviewRubricCriterionImportCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.FileProcessingPort;
import com.sep.vox.application.port.output.JsonSerializationPort;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.application.response.input.importfile.PreviewRubricCriterionImportResponse;
import com.sep.vox.application.response.output.ParseImportFileResult;
import com.sep.vox.domain.model.importfile.ImportRow;
import com.sep.vox.domain.model.importfile.ImportSession;
import com.sep.vox.domain.model.importfile.ImportType;
import com.sep.vox.domain.model.rubric.Rubric;
import com.sep.vox.domain.model.rubric.RubricOwnerType;
import com.sep.vox.domain.model.rubric.RubricVersion;
import com.sep.vox.domain.model.school.SchoolUser;
import com.sep.vox.domain.model.user.User;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import com.sep.vox.domain.message.RubricSystemMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;

@Service
@RequiredArgsConstructor
public class PreviewSystemRubricCriterionImportFromFileUseCase implements IUseCase<PreviewRubricCriterionImportCommand, PreviewRubricCriterionImportResponse> {

    private final RubricVersionRepository rubricVersionRepository;
    private final RubricRepository rubricRepository;
    private final ImportSessionRepository importSessionRepository;
    private final ImportRowRepository importRowRepository;
    private final FileProcessingPort fileProcessingPort;
    private final JsonSerializationPort jsonSerializationPort;
    private final UserRepository userRepository;
    private final SchoolUserRepository schoolUserRepository;
    private final UserContextPort userContextPort;

    @Override
    @Transactional
    public PreviewRubricCriterionImportResponse execute(PreviewRubricCriterionImportCommand command) {
        UUID currentUserId = requireActiveCurrentUser();
        requireSchoolMemberWhenSchoolScoped(command, currentUserId);
        requireOwnedRubricVersion(command);

        ParseImportFileResult parsedResult = parseNonEmptyFile(command);
        Instant expiresAt = Instant.now().plus(1, ChronoUnit.DAYS);

        UUID generatedSessionId = saveSessionWithRows(command, parsedResult, expiresAt);

        return new PreviewRubricCriterionImportResponse(
                generatedSessionId, command.file().fileName(), parsedResult.originalHeaders(),
                parsedResult.suggestedMapping(), parsedResult.sampleRows(), parsedResult.totalRows(), expiresAt
        );
    }

    private UUID requireActiveCurrentUser() {
        UUID currentUserId = userContextPort.getCurrentAuthenticatedUserId();
        User currentUser = userRepository.findById(currentUserId).orElseThrow(() -> new UnauthorizedException(RubricSystemMessages.ACCOUNT_DOES_NOT_EXIST));
        if (currentUser.getStatus() != UserStatus.ACTIVE) throw new UnauthorizedException(RubricSystemMessages.ACCOUNT_LOCKED);
        return currentUserId;
    }

    // Security: a school-scoped call must come from a member of that same school.
    private void requireSchoolMemberWhenSchoolScoped(PreviewRubricCriterionImportCommand command, UUID currentUserId) {
        if (command.schoolId() != null) {
            SchoolUser schoolUser = schoolUserRepository.findByUserId(currentUserId).orElseThrow(() -> new ForbiddenException(RubricSystemMessages.DOES_NOT_BELONG_ANY_SCHOOL));
            if (!schoolUser.getSchoolId().equals(command.schoolId())) throw new ForbiddenException(RubricSystemMessages.INTRUSION_INTO_DATA_ANOTHER_SCHOOL_DENIED);
        }
    }

    // Security: without a school id the rubric must be a SYSTEM rubric; with one it must belong to that school.
    private void requireOwnedRubricVersion(PreviewRubricCriterionImportCommand command) {
        RubricVersion version = rubricVersionRepository.findById(command.rubricVersionId())
                .orElseThrow(() -> new ResourceNotFoundException(RubricSystemMessages.REQUESTED_VERSION_NOT_FOUND));
        Rubric rubric = rubricRepository.findById(version.getRubricId())
                .orElseThrow(() -> new ResourceNotFoundException(RubricSystemMessages.PARENT_RUBRIC_NOT_FOUND));

        if (command.schoolId() == null && rubric.getOwnerType() != RubricOwnerType.SYSTEM) {
            throw new ForbiddenException(RubricSystemMessages.SYSTEM_ADMIN_NOT_ALLOWED_INTERFERE_RUBRIC);
        }
        if (command.schoolId() != null && (rubric.getOwnerType() != RubricOwnerType.SCHOOL || !rubric.getSchoolId().equals(command.schoolId()))) {
            throw new ForbiddenException(RubricSystemMessages.RUBRIC_NOT_OWNED_YOUR_SCHOOL);
        }
    }

    private ParseImportFileResult parseNonEmptyFile(PreviewRubricCriterionImportCommand command) {
        ParseImportFileResult parsedResult = fileProcessingPort.parse(command.file(), ImportType.RUBRIC_CRITERION);
        if (parsedResult.rows() == null || parsedResult.rows().isEmpty()) {
            throw new LocalizedIllegalArgumentException(RubricSystemMessages.UPLOADED_FILE_EMPTY_NO_VALID_DATA);
        }
        return parsedResult;
    }

    private UUID saveSessionWithRows(PreviewRubricCriterionImportCommand command, ParseImportFileResult parsedResult,
                                     Instant expiresAt) {
        ImportSession session = ImportSession.previewedForEntity(
            command.schoolId(),
            ImportType.RUBRIC_CRITERION,
            command.file().fileName(),
            jsonSerializationPort.toJson(parsedResult.originalHeaders()),
            jsonSerializationPort.toJson(parsedResult.suggestedMapping()),
            parsedResult.rows().size(),
            expiresAt,
            command.rubricVersionId());

        ImportSession savedSession = importSessionRepository.save(session);
        UUID generatedSessionId = savedSession.getId();

        List<ImportRow> importRows = IntStream.range(0, parsedResult.rows().size())
                .mapToObj(i -> ImportRow.pending(
                    generatedSessionId,
                    i + 1,
                    jsonSerializationPort.toJson(parsedResult.rows().get(i)))).toList();

        importRowRepository.saveAll(importRows);
        return generatedSessionId;
    }
}
