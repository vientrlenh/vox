package com.sep.vox.application.usecase.framework;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sep.vox.application.exception.DataConflictException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.command.framework.CreateFrameworkCriterionBandsCommand;
import com.sep.vox.application.port.input.command.framework.CreateFrameworkCriterionBandsCommand.CriterionBandItemCommand;
import com.sep.vox.application.port.input.usecase.framework.CreateFrameworkCriterionBandsUseCase;
import com.sep.vox.domain.model.framework.FrameworkCriterion;
import com.sep.vox.domain.model.framework.FrameworkCriterionBand;
import com.sep.vox.domain.model.framework.FrameworkResultBand;
import com.sep.vox.domain.model.framework.FrameworkVersion;
import com.sep.vox.domain.model.framework.FrameworkVersionStatus;
import com.sep.vox.domain.repository.FrameworkCriterionBandRepository;
import com.sep.vox.domain.repository.FrameworkCriterionRepository;
import com.sep.vox.domain.repository.FrameworkResultBandRepository;
import com.sep.vox.domain.repository.FrameworkVersionRepository;
import com.sep.vox.domain.valueobject.framework.FrameworkCriterionSignals;
import com.sep.vox.domain.message.FrameworkMessages;
import com.sep.vox.support.MessageTestSupport;

public class CreateFrameworkCriterionBandsUseCaseTests {

    private FrameworkVersionRepository frameworkVersionRepository;
    private FrameworkCriterionRepository frameworkCriterionRepository;
    private FrameworkCriterionBandRepository frameworkCriterionBandRepository;
    private FrameworkResultBandRepository frameworkResultBandRepository;
    private CreateFrameworkCriterionBandsUseCase useCase;

    private final UUID frameworkId = UUID.randomUUID();
    private final UUID versionId = UUID.randomUUID();
    private final UUID criterionId = UUID.randomUUID();
    private final Instant now = Instant.now();

    @BeforeEach
    void setUp() {
        frameworkVersionRepository = mock(FrameworkVersionRepository.class);
        frameworkCriterionRepository = mock(FrameworkCriterionRepository.class);
        frameworkCriterionBandRepository = mock(FrameworkCriterionBandRepository.class);
        frameworkResultBandRepository = mock(FrameworkResultBandRepository.class);
        useCase = new CreateFrameworkCriterionBandsUseCase(
                frameworkVersionRepository, frameworkCriterionRepository,
                frameworkCriterionBandRepository, frameworkResultBandRepository);

        FrameworkVersion version = FrameworkVersion.builder()
            .id(versionId)
            .frameworkId(frameworkId)
            .code("V1_0")
            .name("Version 1.0")
            .description("Desc")
            .version(1)
            .effectiveFrom(now)
            .effectiveTo(now.plus(30, ChronoUnit.DAYS))
            .status(FrameworkVersionStatus.DRAFT)
            .build();
        when(frameworkVersionRepository.findById(versionId)).thenReturn(Optional.of(version));

        FrameworkCriterion criterion = FrameworkCriterion.builder()
            .id(criterionId)
            .frameworkVersionId(versionId)
            .code("C1")
            .name("Criterion 1")
            .description("Desc")
            .order(1)
            .build();
        when(frameworkCriterionRepository.findById(criterionId)).thenReturn(Optional.of(criterion));

        FrameworkResultBand resultBand = FrameworkResultBand.builder()
            .id(UUID.randomUUID())
            .frameworkVersionId(versionId)
            .code("RB1")
            .label("Label")
            .description("Desc")
            .order(1)
            .build();
        when(frameworkResultBandRepository.findByFrameworkVersionIdAndCodeIn(any(), any())).thenAnswer(invocation -> {
            Set<String> codes = invocation.getArgument(1);
            return List.of(resultBand).stream().filter(rb -> codes.contains(rb.getCode())).collect(Collectors.toList());
        });

    }

    private CriterionBandItemCommand bandItem(String resultBandCode) {
        return new CriterionBandItemCommand(resultBandCode, "Descriptor",
                new FrameworkCriterionSignals(List.of()), new FrameworkCriterionSignals(List.of()));
    }

    @Test
    void should_create_bands_when_result_band_code_matches() {
        when(frameworkCriterionBandRepository.saveAll(any())).thenAnswer(invocation -> {
            List<FrameworkCriterionBand> bands = invocation.getArgument(0);
            bands.forEach(b -> b.setId(UUID.randomUUID()));
            return bands;
        });

        CreateFrameworkCriterionBandsCommand command = new CreateFrameworkCriterionBandsCommand(frameworkId, versionId, criterionId, List.of(bandItem("rb1")));
        List<UUID> ids = useCase.execute(command);

        assertThat(ids).hasSize(1);
        assertThat(ids.get(0)).isNotNull();
    }

    @Test
    void should_throw_illegal_state_when_repository_reports_a_data_conflict() {
        when(frameworkCriterionBandRepository.saveAll(any())).thenThrow(new DataConflictException("unique violation", null));
        CreateFrameworkCriterionBandsCommand command = new CreateFrameworkCriterionBandsCommand(frameworkId, versionId, criterionId, List.of(bandItem("rb1")));

        assertThatThrownBy(() -> useCase.execute(command))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(FrameworkMessages.RESULT_CODE_ALREADY_HAS_BAND_ASSIGNED.key());
        org.assertj.core.api.Assertions.assertThat(MessageTestSupport.text(FrameworkMessages.RESULT_CODE_ALREADY_HAS_BAND_ASSIGNED, MessageTestSupport.ENGLISH)).isEqualTo("The result code already has a band assigned for this criterion");
        org.assertj.core.api.Assertions.assertThat(MessageTestSupport.text(FrameworkMessages.RESULT_CODE_ALREADY_HAS_BAND_ASSIGNED, MessageTestSupport.VIETNAMESE)).isEqualTo("M\u00e3 k\u1ebft qu\u1ea3 \u0111\u00e3 c\u00f3 m\u1ee9c \u0111\u01b0\u1ee3c g\u00e1n cho ti\u00eau ch\u00ed n\u00e0y.");
    }

    @Test
    void should_throw_not_found_when_version_missing() {
        when(frameworkVersionRepository.findById(versionId)).thenReturn(Optional.empty());
        CreateFrameworkCriterionBandsCommand command = new CreateFrameworkCriterionBandsCommand(frameworkId, versionId, criterionId, List.of(bandItem("rb1")));

        assertThrows(ResourceNotFoundException.class, () -> useCase.execute(command));
    }

    @Test
    void should_throw_when_version_not_draft() {
        FrameworkVersion activeVersion = FrameworkVersion.builder()
            .id(versionId)
            .frameworkId(frameworkId)
            .code("V1_0")
            .name("Version 1.0")
            .description("Desc")
            .version(1)
            .effectiveFrom(now)
            .effectiveTo(now.plus(30, ChronoUnit.DAYS))
            .status(FrameworkVersionStatus.PUBLISHED)
            .build();
        when(frameworkVersionRepository.findById(versionId)).thenReturn(Optional.of(activeVersion));
        CreateFrameworkCriterionBandsCommand command = new CreateFrameworkCriterionBandsCommand(frameworkId, versionId, criterionId, List.of(bandItem("rb1")));

        assertThrows(IllegalArgumentException.class, () -> useCase.execute(command));
    }

    @Test
    void should_throw_when_criterion_belongs_to_different_version() {
        FrameworkCriterion otherCriterion = FrameworkCriterion.builder()
            .id(criterionId)
            .frameworkVersionId(UUID.randomUUID())
            .code("C1")
            .name("Criterion 1")
            .description("Desc")
            .order(1)
            .build();
        when(frameworkCriterionRepository.findById(criterionId)).thenReturn(Optional.of(otherCriterion));
        CreateFrameworkCriterionBandsCommand command = new CreateFrameworkCriterionBandsCommand(frameworkId, versionId, criterionId, List.of(bandItem("rb1")));

        assertThrows(IllegalArgumentException.class, () -> useCase.execute(command));
    }

    @Test
    void should_throw_when_result_band_code_unknown() {
        CreateFrameworkCriterionBandsCommand command = new CreateFrameworkCriterionBandsCommand(frameworkId, versionId, criterionId, List.of(bandItem("unknown")));

        assertThrows(IllegalArgumentException.class, () -> useCase.execute(command));
    }

    @Test
    void should_throw_when_duplicate_result_band_code_in_batch() {
        CreateFrameworkCriterionBandsCommand command = new CreateFrameworkCriterionBandsCommand(frameworkId, versionId, criterionId,
                List.of(bandItem("rb1"), bandItem("RB1")));

        assertThrows(IllegalArgumentException.class, () -> useCase.execute(command));
    }
}
