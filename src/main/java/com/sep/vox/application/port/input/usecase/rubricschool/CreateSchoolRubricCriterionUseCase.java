package com.sep.vox.application.port.input.usecase.rubricschool;

import com.sep.vox.domain.model.school.School;
import com.sep.vox.domain.model.school.SchoolUser;
import com.sep.vox.domain.service.rubric.RubricOrderValidator;
import com.sep.vox.domain.service.rubric.ScoreRangeValidator;
import com.sep.vox.application.common.StringNormalization;
import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.exception.UnauthorizedException;
import com.sep.vox.application.port.input.command.rubricschool.CreateSchoolRubricCriteriaCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.model.rubric.Rubric;
import com.sep.vox.domain.model.rubric.RubricCriterion;
import com.sep.vox.domain.model.rubric.RubricStatus;
import com.sep.vox.domain.model.rubric.RubricVersion;
import com.sep.vox.domain.model.user.User;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.*;
import com.sep.vox.domain.valueobject.rubric.RubricCriterionExample;
import com.sep.vox.domain.valueobject.rubric.RubricCriterionExamples;
import com.sep.vox.application.exception.DataConflictException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import com.sep.vox.domain.message.RubricSchoolMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;

@Service
@RequiredArgsConstructor
public class CreateSchoolRubricCriterionUseCase implements IUseCase<CreateSchoolRubricCriteriaCommand, List<UUID>> {

    private final RubricCriterionRepository rubricCriterionRepository;
    private final RubricVersionRepository rubricVersionRepository;
    private final RubricRepository rubricRepository;
    private final UserRepository userRepository;
    private final UserContextPort userContextPort;
    private final SchoolRepository schoolRepository;
    private final SchoolUserRepository schoolUserRepository;

    @Override
    @Transactional
    public List<UUID> execute(CreateSchoolRubricCriteriaCommand command) {
        UUID currentUserId = userContextPort.getCurrentAuthenticatedUserId();
        User currentUser = userRepository.findById(currentUserId)
                .orElseThrow(() -> new UnauthorizedException(RubricSchoolMessages.ACCOUNT_NOT_FOUND));

        if (currentUser.getStatus() != UserStatus.ACTIVE) {
            throw new UnauthorizedException(RubricSchoolMessages.YOUR_ACCOUNT_HAS_BEEN_LOCKED);
        }

        RubricVersion version = loadDraftVersionOwnedBySchool(command, currentUserId);
        requireActiveSchool(command.schoolId());

        Set<String> uniqueCodes = new HashSet<>();
        Set<UUID> uniqueFrameworkIds = new HashSet<>();
        Set<Integer> ordersSoFar = collectStoredOrders(command.versionId());

        List<RubricCriterion> criteriaToSave = command.criteria().stream()
                .map(cCmd -> toCriterion(version, cCmd, uniqueCodes, uniqueFrameworkIds, ordersSoFar))
                .collect(Collectors.toList());

        saveCriteria(criteriaToSave);

        return criteriaToSave.stream().map(c -> c.getId()).collect(Collectors.toList());
    }

    // Orders already stored in the version plus the new ones of this batch, to reject duplicate orders.
    private Set<Integer> collectStoredOrders(UUID versionId) {
        Set<Integer> ordersSoFar = new HashSet<>();
        rubricCriterionRepository.findByRubricVersionId(versionId)
                .forEach(c -> ordersSoFar.add(c.getOrder()));
        return ordersSoFar;
    }

    private void saveCriteria(List<RubricCriterion> criteriaToSave) {
        try {
            rubricCriterionRepository.saveAll(criteriaToSave);
        } catch (DataConflictException e) {
            throw new LocalizedIllegalArgumentException(RubricSchoolMessages.DATA_SAVE_ERROR_CRITERION_CODE_FRAMEWORK);
        }
    }

    private RubricVersion loadDraftVersionOwnedBySchool(CreateSchoolRubricCriteriaCommand command, UUID currentUserId) {
        RubricVersion version = rubricVersionRepository.findById(command.versionId())
                .orElseThrow(() -> new ResourceNotFoundException(RubricSchoolMessages.RUBRIC_VERSION_NOT_FOUND));

        if (version.getStatus() != RubricStatus.DRAFT) {
            throw new LocalizedIllegalArgumentException(RubricSchoolMessages.CRITERIA_CAN_ONLY_ADDED_WHILE_RUBRIC);
        }

        Rubric rubric = rubricRepository.findById(version.getRubricId())
                .orElseThrow(() -> new ResourceNotFoundException(RubricSchoolMessages.PARENT_RUBRIC_NOT_FOUND));

        SchoolUser schoolUser = schoolUserRepository.findByUserId(currentUserId)
                .orElseThrow(() -> new ForbiddenException(RubricSchoolMessages.YOUR_ACCOUNT_NOT_LINKED_ANY_SCHOOL));

        if (!rubric.getSchoolId().equals(command.schoolId()) || !schoolUser.getSchoolId().equals(rubric.getSchoolId())) {
            throw new ForbiddenException(RubricSchoolMessages.SECURITY_YOU_NOT_ALLOWED_EDIT_RUBRIC);
        }
        return version;
    }

    private void requireActiveSchool(UUID schoolId) {
        School school = schoolRepository.findById(schoolId)
                .orElseThrow(() -> new ResourceNotFoundException(RubricSchoolMessages.SCHOOL_NOT_FOUND));

        if (!school.isActive()) {
            throw new ForbiddenException(RubricSchoolMessages.ACTION_DENIED_SCHOOL_DISABLED_SYSTEM);
        }
    }

    private RubricCriterion toCriterion(RubricVersion version,
                                        CreateSchoolRubricCriteriaCommand.CriterionItemCommand cCmd,
                                        Set<String> uniqueCodes, Set<UUID> uniqueFrameworkIds,
                                        Set<Integer> ordersSoFar) {
        String safeCode = StringNormalization.trimAndCollapseSpaces(cCmd.code());
        String safeName = StringNormalization.trimAndCollapseSpaces(cCmd.name());

        requireUniqueInBatch(cCmd, safeCode, safeName, uniqueCodes, uniqueFrameworkIds);
        requireValidScoresAndWeight(cCmd, safeCode);
        RubricOrderValidator.assertNoDuplicateOrder(ordersSoFar, cCmd.order(), safeName);
        ScoreRangeValidator.assertWithinScale(version.getScoringScaleMin(), version.getScoringScaleMax(),
                cCmd.minScore(), cCmd.maxScore(), safeName);

        return RubricCriterion.create(
                version.getId(), cCmd.frameworkCriterionId(), safeCode, safeName,
                cCmd.description() != null ? StringNormalization.trimAndCollapseSpaces(cCmd.description()) : null,
                toExamples(cCmd), cCmd.weight(), cCmd.minScore(), cCmd.maxScore(), cCmd.order(), cCmd.isRequired());
    }

    private void requireUniqueInBatch(CreateSchoolRubricCriteriaCommand.CriterionItemCommand cCmd,
                                      String safeCode, String safeName,
                                      Set<String> uniqueCodes, Set<UUID> uniqueFrameworkIds) {
        if (!uniqueCodes.add(safeCode)) {
            throw new LocalizedIllegalArgumentException(RubricSchoolMessages.SUBMITTED_DATA_REPEATS_CRITERION_CODE_CODE, safeCode);
        }

        if (!uniqueFrameworkIds.add(cCmd.frameworkCriterionId())) {
            throw new LocalizedIllegalArgumentException(RubricSchoolMessages.SUBMITTED_DATA_REPEATS_FRAMEWORK_CRITERION_CRITERION, safeName);
        }
    }

    private void requireValidScoresAndWeight(CreateSchoolRubricCriteriaCommand.CriterionItemCommand cCmd, String safeCode) {
        if (cCmd.minScore().compareTo(cCmd.maxScore()) > 0) {
            throw new LocalizedIllegalArgumentException(RubricSchoolMessages.CRITERION_FLOOR_SCORE_MUST_NOT_GREATER, safeCode);
        }
        // Guard added 2026-08-14: it used to check only >= 0, so the REST path took a percentage (20)
        // directly while the file import path divides by 100 before saving (see
        // RubricCriterionImportCommitHandler). The same "20%" produced two values 100 times apart, and
        // it only blew up at publish time when the weights did not add up.
        if (cCmd.weight() != null
                && (cCmd.weight().compareTo(BigDecimal.ZERO) < 0
                        || cCmd.weight().compareTo(BigDecimal.ONE) > 0)) {
            throw new LocalizedIllegalArgumentException(RubricSchoolMessages.CRITERION_WEIGHT_MUST_BETWEEN_0_AND, safeCode);
        }
    }

    private RubricCriterionExamples toExamples(CreateSchoolRubricCriteriaCommand.CriterionItemCommand cCmd) {
        if (cCmd.examples() == null || cCmd.examples().isEmpty()) {
            return null;
        }
        List<RubricCriterionExample> exampleList = cCmd.examples().stream()
                .map(exCmd -> new RubricCriterionExample(exCmd.transcript(), exCmd.explanation(), exCmd.expectedScore()))
                .toList();
        return new RubricCriterionExamples(exampleList);
    }
}