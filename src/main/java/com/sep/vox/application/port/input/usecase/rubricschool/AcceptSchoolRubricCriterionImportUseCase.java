package com.sep.vox.application.port.input.usecase.rubricschool;

import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.exception.UnauthorizedException;
import com.sep.vox.application.port.input.command.rubricsystem.AcceptRubricCriterionImportCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.JsonSerializationPort;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.application.response.input.importfile.AcceptRubricCriterionImportResponse;
import com.sep.vox.domain.model.importfile.ImportSession;
import com.sep.vox.domain.model.importfile.ImportSessionStatus;
import com.sep.vox.domain.model.importfile.ImportType;
import com.sep.vox.domain.model.rubric.Rubric;
import com.sep.vox.domain.model.rubric.RubricOwnerType;
import com.sep.vox.domain.model.rubric.RubricVersion;
import com.sep.vox.domain.model.school.SchoolUser;
import com.sep.vox.domain.model.user.User;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.ImportSessionRepository;
import com.sep.vox.domain.repository.RubricRepository;
import com.sep.vox.domain.repository.RubricVersionRepository;
import com.sep.vox.domain.repository.SchoolUserRepository;
import com.sep.vox.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;
import com.sep.vox.domain.message.RubricSchoolMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;

@Service
@RequiredArgsConstructor
public class AcceptSchoolRubricCriterionImportUseCase implements IUseCase<AcceptRubricCriterionImportCommand, AcceptRubricCriterionImportResponse> {

    private final ImportSessionRepository importSessionRepository;
    private final RubricVersionRepository rubricVersionRepository;
    private final RubricRepository rubricRepository;
    private final UserRepository userRepository;
    private final SchoolUserRepository schoolUserRepository;
    private final UserContextPort userContextPort;
    private final JsonSerializationPort jsonSerializationPort;

    @Override
    @Transactional
    public AcceptRubricCriterionImportResponse execute(AcceptRubricCriterionImportCommand command) {
        if (command.schoolId() == null) {
            throw new LocalizedIllegalArgumentException(RubricSchoolMessages.INVALID_REQUEST_SCHOOL_ID_MISSING_SCHOOL);
        }

        requireActiveSchoolMember(command.schoolId());
        ImportSession session = loadPreviewedSessionOfSchool(command);
        requireSchoolOwnedRubric(session, command.schoolId());

        queueForAsyncProcessing(session, command);

        return new AcceptRubricCriterionImportResponse(
                session.getId(),
                session.getTotalRows(),
                0, 0, 0,
                session.getStatus().name()
        );
    }

    private void queueForAsyncProcessing(ImportSession session, AcceptRubricCriterionImportCommand command) {
        if (command.confirmedMapping() != null) {
            String mappingJson = jsonSerializationPort.toJson(command.confirmedMapping());
            session.setConfirmedMappingJson(mappingJson);
        }

        // Hand over to the async worker: the scheduler picks up QUEUED sessions with zero attempts.
        session.setStatus(ImportSessionStatus.QUEUED);
        session.setAttempts(0);

        importSessionRepository.save(session);
    }

    private void requireActiveSchoolMember(UUID schoolId) {
        UUID currentUserId = userContextPort.getCurrentAuthenticatedUserId();
        User currentUser = userRepository.findById(currentUserId)
                .orElseThrow(() -> new UnauthorizedException(RubricSchoolMessages.ACCOUNT_DOES_NOT_EXIST));
        if (currentUser.getStatus() != UserStatus.ACTIVE) {
            throw new UnauthorizedException(RubricSchoolMessages.ACCOUNT_LOCKED);
        }

        SchoolUser schoolUser = schoolUserRepository.findByUserId(currentUserId)
                .orElseThrow(() -> new ForbiddenException(RubricSchoolMessages.YOU_DO_NOT_BELONG_ANY_SCHOOL));

        // Security: the school id in the URL must match the caller's real school.
        if (!schoolUser.getSchoolId().equals(schoolId)) {
            throw new ForbiddenException(RubricSchoolMessages.YOU_NOT_ALLOWED_OPERATE_ON_DATA);
        }
    }

    private ImportSession loadPreviewedSessionOfSchool(AcceptRubricCriterionImportCommand command) {
        ImportSession session = importSessionRepository.findById(command.sessionId())
                .orElseThrow(() -> new ResourceNotFoundException(RubricSchoolMessages.MATCHING_IMPORT_SESSION_NOT_FOUND));

        if (session.getType() != ImportType.RUBRIC_CRITERION || session.getImportedEntityId() == null) {
            throw new LocalizedIllegalArgumentException(RubricSchoolMessages.IMPORT_SESSION_NOT_VALID);
        }

        // Confirmation is only allowed after the preview step succeeded.
        if (session.getStatus() != ImportSessionStatus.PREVIEWED) {
            throw new LocalizedIllegalArgumentException(RubricSchoolMessages.SESSION_STATUS_DOES_NOT_ALLOW_CONFIRMING);
        }

        // Security: a session id of another school must not be accepted through this school's URL.
        if (!session.getSchoolId().equals(command.schoolId())) {
            throw new ForbiddenException(RubricSchoolMessages.SESSION_DOES_NOT_BELONG_YOUR_SCHOOL);
        }
        return session;
    }

    private void requireSchoolOwnedRubric(ImportSession session, UUID schoolId) {
        RubricVersion version = rubricVersionRepository.findById(session.getImportedEntityId())
                .orElseThrow(() -> new ResourceNotFoundException(RubricSchoolMessages.TARGET_RUBRIC_VERSION_NOT_FOUND));
        Rubric rubric = rubricRepository.findById(version.getRubricId())
                .orElseThrow(() -> new ResourceNotFoundException(RubricSchoolMessages.PARENT_RUBRIC_ADD_CRITERIA_NOT_FOUND));

        // Security: a school admin must never change system rubrics or another school's rubrics.
        if (rubric.getOwnerType() != RubricOwnerType.SCHOOL || !rubric.getSchoolId().equals(schoolId)) {
            throw new ForbiddenException(RubricSchoolMessages.SECURITY_YOU_MAY_ONLY_OPERATE_ON);
        }
    }
}