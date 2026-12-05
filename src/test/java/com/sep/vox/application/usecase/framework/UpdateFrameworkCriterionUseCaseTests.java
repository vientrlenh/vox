package com.sep.vox.application.usecase.framework;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.sep.vox.application.exception.DataConflictException;
import com.sep.vox.application.port.input.command.framework.UpdateFrameworkCriterionCommand;
import com.sep.vox.application.port.input.usecase.framework.UpdateFrameworkCriterionUseCase;
import com.sep.vox.domain.model.framework.FrameworkCriterion;
import com.sep.vox.domain.model.framework.FrameworkVersion;
import com.sep.vox.domain.model.framework.FrameworkVersionStatus;
import com.sep.vox.domain.repository.FrameworkCriterionRepository;
import com.sep.vox.domain.repository.FrameworkVersionRepository;
import com.sep.vox.domain.message.FrameworkMessages;
import com.sep.vox.support.MessageTestSupport;

@ExtendWith(MockitoExtension.class)
class UpdateFrameworkCriterionUseCaseTests {

    private final UUID frameworkId = UUID.randomUUID();
    private final UUID versionId = UUID.randomUUID();
    private final UUID criterionId = UUID.randomUUID();

    @Mock
    private FrameworkVersionRepository frameworkVersionRepository;

    @Mock
    private FrameworkCriterionRepository frameworkCriterionRepository;

    @InjectMocks
    private UpdateFrameworkCriterionUseCase useCase;

    @Test
    void execute_throwsIllegalStateWhenTheRepositoryReportsADataConflict() {
        FrameworkVersion draftVersion = FrameworkVersion.builder()
            .id(versionId)
            .frameworkId(frameworkId)
            .status(FrameworkVersionStatus.DRAFT)
            .build();
        FrameworkCriterion criterion = FrameworkCriterion.builder()
            .id(criterionId)
            .frameworkVersionId(versionId)
            .code("FLUENCY")
            .order(1)
            .build();
        when(frameworkVersionRepository.findById(versionId)).thenReturn(Optional.of(draftVersion));
        when(frameworkCriterionRepository.findById(criterionId)).thenReturn(Optional.of(criterion));
        when(frameworkCriterionRepository.findByFrameworkVersionId(versionId)).thenReturn(List.of(criterion));
        when(frameworkCriterionRepository.save(any(FrameworkCriterion.class)))
            .thenThrow(new DataConflictException("unique violation", null));
        UpdateFrameworkCriterionCommand command = new UpdateFrameworkCriterionCommand(
            frameworkId, versionId, criterionId, "FLUENCY", "Fluency", "Speaks smoothly", true, 1);

        assertThatThrownBy(() -> useCase.execute(command))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(FrameworkMessages.CRITERION_CODE_ALREADY_EXISTS.key());
        org.assertj.core.api.Assertions.assertThat(MessageTestSupport.text(FrameworkMessages.CRITERION_CODE_ALREADY_EXISTS, MessageTestSupport.ENGLISH)).isEqualTo("Criterion code already exists");
        org.assertj.core.api.Assertions.assertThat(MessageTestSupport.text(FrameworkMessages.CRITERION_CODE_ALREADY_EXISTS, MessageTestSupport.VIETNAMESE)).isEqualTo("M\u00e3 ti\u00eau ch\u00ed \u0111\u00e3 t\u1ed3n t\u1ea1i.");
    }

    private FrameworkCriterion storedCriterion() {
        FrameworkVersion draftVersion = FrameworkVersion.builder()
            .id(versionId).frameworkId(frameworkId).status(FrameworkVersionStatus.DRAFT).build();
        FrameworkCriterion criterion = FrameworkCriterion.builder()
            .id(criterionId).frameworkVersionId(versionId).code("FLUENCY").name("Fluency")
            .description("Stored").order(1).build();
        when(frameworkVersionRepository.findById(versionId)).thenReturn(Optional.of(draftVersion));
        when(frameworkCriterionRepository.findById(criterionId)).thenReturn(Optional.of(criterion));
        when(frameworkCriterionRepository.findByFrameworkVersionId(versionId)).thenReturn(List.of(criterion));
        return criterion;
    }

    @Test
    void execute_keepsTheDescriptionWhenItIsNotProvided() {
        FrameworkCriterion criterion = storedCriterion();

        useCase.execute(new UpdateFrameworkCriterionCommand(
            frameworkId, versionId, criterionId, "FLUENCY", "Fluency", null, false, 1));

        assertThat(criterion.getDescription()).isEqualTo("Stored");
    }

    @Test
    void execute_clearsTheDescriptionWhenNullIsProvided() {
        FrameworkCriterion criterion = storedCriterion();

        useCase.execute(new UpdateFrameworkCriterionCommand(
            frameworkId, versionId, criterionId, "FLUENCY", "Fluency", null, true, 1));

        assertThat(criterion.getDescription()).isNull();
    }

    @Test
    void execute_storesTheNormalizedDescriptionWhenATextIsProvided() {
        FrameworkCriterion criterion = storedCriterion();

        useCase.execute(new UpdateFrameworkCriterionCommand(
            frameworkId, versionId, criterionId, "FLUENCY", "Fluency", "  New   text ", true, 1));

        assertThat(criterion.getDescription()).isEqualTo("New text");
    }
}
