package com.sep.vox.application.port.input.usecase.rubricsystem;

import com.sep.vox.domain.model.user.User;
import com.sep.vox.domain.service.rubric.RubricOrderValidator;
import com.sep.vox.domain.service.rubric.RubricResultBandValidator;
import com.sep.vox.domain.service.rubric.ScoreRangeValidator;
import com.sep.vox.application.common.StringNormalization;
import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.exception.UnauthorizedException;
import com.sep.vox.application.port.input.command.rubricsystem.CreateSystemRubricResultBandsCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.model.rubric.Rubric;
import com.sep.vox.domain.model.rubric.RubricOwnerType;
import com.sep.vox.domain.model.rubric.RubricResultBand;
import com.sep.vox.domain.model.rubric.RubricStatus;
import com.sep.vox.domain.model.rubric.RubricVersion;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.*;
import com.sep.vox.application.exception.DataConflictException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;
import com.sep.vox.domain.message.RubricSystemMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;

@Service
@RequiredArgsConstructor
public class CreateSystemRubricResultBandsUseCase implements IUseCase<CreateSystemRubricResultBandsCommand, List<UUID>> {

    private final RubricResultBandRepository rubricResultBandRepository;
    private final RubricVersionRepository rubricVersionRepository;
    private final RubricRepository rubricRepository;
    private final UserContextPort userContextPort;
    private final UserRepository userRepository;

    @Override
    @Transactional
    public List<UUID> execute(CreateSystemRubricResultBandsCommand command) {
        requireActiveCurrentUser();
        RubricVersion version = loadDraftVersionOfSystemRubric(command.versionId());

        Set<String> uniqueCodes = new HashSet<>();
        // Bands already stored in the version plus the new bands of this batch, to check score-range overlap.
        // A TreeMap keyed by scoreMin checks each band in O(log n) instead of scanning a List in O(n)
        // (O(n log n) for the batch instead of O(n^2)).
        NavigableMap<BigDecimal, RubricResultBand> bandsSoFarByMin = new TreeMap<>();
        Set<Integer> ordersSoFar = collectStoredBands(command.versionId(), bandsSoFarByMin);

        List<RubricResultBand> bandsToSave = command.resultBands().stream()
                .map(bCmd -> toResultBand(version, bCmd, uniqueCodes, bandsSoFarByMin, ordersSoFar))
                .toList();

        // Take the ids from the saved bands (the database assigned them), not from the original bandsToSave.
        return saveBands(bandsToSave).stream().map(b -> b.getId()).toList();
    }

    private void requireActiveCurrentUser() {
        UUID currentUserId = userContextPort.getCurrentAuthenticatedUserId();
        User currentUser = userRepository.findById(currentUserId)
                .orElseThrow(() -> new UnauthorizedException(RubricSystemMessages.ACCOUNT_NOT_FOUND));

        if (currentUser.getStatus() != UserStatus.ACTIVE) {
            throw new UnauthorizedException(RubricSystemMessages.YOUR_ACCOUNT_BEEN_LOCKED);
        }
    }

    private RubricVersion loadDraftVersionOfSystemRubric(UUID versionId) {
        RubricVersion version = rubricVersionRepository.findById(versionId)
                .orElseThrow(() -> new ResourceNotFoundException(RubricSystemMessages.RUBRIC_VERSION_NOT_FOUND));

        if (version.getStatus() != RubricStatus.DRAFT) {
            throw new LocalizedIllegalArgumentException(RubricSystemMessages.RESULT_BANDS_ADDED_WHILE_RUBRIC_DRAFT);
        }

        // Authorization: a System Admin must not edit a school's rubric.
        Rubric rubric = rubricRepository.findById(version.getRubricId())
                .orElseThrow(() -> new ResourceNotFoundException(RubricSystemMessages.PARENT_RUBRIC_NOT_FOUND));

        if (rubric.getOwnerType() != RubricOwnerType.SYSTEM) {
            throw new ForbiddenException(RubricSystemMessages.RUBRIC_BELONGS_SCHOOL_SYSTEM_ADMIN_NOT_3);
        }
        return version;
    }

    // Fills bandsSoFarByMin with the stored bands and returns their orders, which the new orders of this
    // batch are accumulated into to reject duplicates.
    private Set<Integer> collectStoredBands(UUID versionId, NavigableMap<BigDecimal, RubricResultBand> bandsSoFarByMin) {
        Set<Integer> ordersSoFar = new HashSet<>();
        rubricResultBandRepository.findByRubricVersionId(versionId)
                .forEach(b -> {
                    bandsSoFarByMin.put(b.getScoreMin(), b);
                    ordersSoFar.add(b.getOrder());
                });
        return ordersSoFar;
    }

    private List<RubricResultBand> saveBands(List<RubricResultBand> bandsToSave) {
        try {
            return rubricResultBandRepository.saveAll(bandsToSave);
        } catch (DataConflictException e) {
            throw new LocalizedIllegalArgumentException(RubricSystemMessages.DATA_SAVE_ERROR_RESULT_BAND_CODE);
        }
    }

    private void requireValidBand(RubricVersion version,
                                  CreateSystemRubricResultBandsCommand.ResultBandItemCommand bCmd,
                                  String safeCode, String safeName, Set<String> uniqueCodes,
                                  NavigableMap<BigDecimal, RubricResultBand> bandsSoFarByMin,
                                  Set<Integer> ordersSoFar) {
        if (!uniqueCodes.add(safeCode)) {
            throw new LocalizedIllegalArgumentException(RubricSystemMessages.SUBMITTED_DATA_REPEATS_RESULT_BAND_CODE, safeCode);
        }

        if (bCmd.mappedScoreMin().compareTo(bCmd.mappedScoreMax()) > 0) {
            throw new LocalizedIllegalArgumentException(RubricSystemMessages.RESULT_BAND_MINIMUM_CONVERTED_SCORE_MUST, safeName);
        }

        RubricResultBandValidator.assertNoOverlap(bandsSoFarByMin, bCmd.mappedScoreMin(), bCmd.mappedScoreMax(), safeName);
        RubricOrderValidator.assertNoDuplicateOrder(ordersSoFar, bCmd.order(), safeName);
        ScoreRangeValidator.assertWithinScale(version.getScoringScaleMin(), version.getScoringScaleMax(),
                bCmd.mappedScoreMin(), bCmd.mappedScoreMax(), safeName);
    }

    private RubricResultBand toResultBand(RubricVersion version,
                                          CreateSystemRubricResultBandsCommand.ResultBandItemCommand bCmd,
                                          Set<String> uniqueCodes,
                                          NavigableMap<BigDecimal, RubricResultBand> bandsSoFarByMin,
                                          Set<Integer> ordersSoFar) {
        String safeCode = StringNormalization.trimAndCollapseSpaces(bCmd.code());
        String safeName = StringNormalization.trimAndCollapseSpaces(bCmd.name());

        requireValidBand(version, bCmd, safeCode, safeName, uniqueCodes, bandsSoFarByMin, ordersSoFar);

        // The id stays null so JPA treats this as a new record and the database generates the UUID.
        RubricResultBand band = RubricResultBand.create(
                version.getId(), safeCode, safeName,
                bCmd.description() != null ? StringNormalization.trimAndCollapseSpaces(bCmd.description()) : null,
                bCmd.mappedScoreMin(), bCmd.mappedScoreMax(), bCmd.order());
        bandsSoFarByMin.put(band.getScoreMin(), band);
        return band;
    }
}
