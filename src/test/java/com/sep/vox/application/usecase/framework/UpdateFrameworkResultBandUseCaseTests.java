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
import com.sep.vox.application.port.input.command.framework.UpdateFrameworkResultBandCommand;
import com.sep.vox.application.port.input.usecase.framework.UpdateFrameworkResultBandUseCase;
import com.sep.vox.domain.model.framework.FrameworkResultBand;
import com.sep.vox.domain.model.framework.FrameworkVersion;
import com.sep.vox.domain.model.framework.FrameworkVersionStatus;
import com.sep.vox.domain.repository.FrameworkResultBandRepository;
import com.sep.vox.domain.repository.FrameworkVersionRepository;
import com.sep.vox.domain.message.FrameworkMessages;
import com.sep.vox.support.MessageTestSupport;

@ExtendWith(MockitoExtension.class)
class UpdateFrameworkResultBandUseCaseTests {

    private final UUID frameworkId = UUID.randomUUID();
    private final UUID versionId = UUID.randomUUID();
    private final UUID bandId = UUID.randomUUID();

    @Mock
    private FrameworkVersionRepository frameworkVersionRepository;

    @Mock
    private FrameworkResultBandRepository frameworkResultBandRepository;

    @InjectMocks
    private UpdateFrameworkResultBandUseCase useCase;

    @Test
    void execute_throwsIllegalStateWhenTheRepositoryReportsADataConflict() {
        FrameworkVersion draftVersion = FrameworkVersion.builder()
            .id(versionId)
            .frameworkId(frameworkId)
            .status(FrameworkVersionStatus.DRAFT)
            .build();
        FrameworkResultBand band = FrameworkResultBand.builder()
            .id(bandId)
            .frameworkVersionId(versionId)
            .code("B1")
            .label("Basic")
            .order(1)
            .build();
        when(frameworkVersionRepository.findById(versionId)).thenReturn(Optional.of(draftVersion));
        when(frameworkResultBandRepository.findById(bandId)).thenReturn(Optional.of(band));
        when(frameworkResultBandRepository.findByFrameworkVersionId(versionId)).thenReturn(List.of(band));
        when(frameworkResultBandRepository.save(any(FrameworkResultBand.class)))
            .thenThrow(new DataConflictException("unique violation", null));
        UpdateFrameworkResultBandCommand command = new UpdateFrameworkResultBandCommand(
            frameworkId, versionId, bandId, "B1", "Basic", "Basic level", true, 1);

        assertThatThrownBy(() -> useCase.execute(command))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(FrameworkMessages.RESULT_CODE_OR_LABEL_ALREADY_EXISTS.key());
        org.assertj.core.api.Assertions.assertThat(MessageTestSupport.text(FrameworkMessages.RESULT_CODE_OR_LABEL_ALREADY_EXISTS, MessageTestSupport.ENGLISH)).isEqualTo("The result code or label already exists for this version");
        org.assertj.core.api.Assertions.assertThat(MessageTestSupport.text(FrameworkMessages.RESULT_CODE_OR_LABEL_ALREADY_EXISTS, MessageTestSupport.VIETNAMESE)).isEqualTo("M\u00e3 k\u1ebft qu\u1ea3 ho\u1eb7c nh\u00e3n k\u1ebft qu\u1ea3 \u0111\u00e3 t\u1ed3n t\u1ea1i trong phi\u00ean b\u1ea3n n\u00e0y.");
    }

    private FrameworkResultBand storedBand() {
        FrameworkVersion draftVersion = FrameworkVersion.builder()
            .id(versionId).frameworkId(frameworkId).status(FrameworkVersionStatus.DRAFT).build();
        FrameworkResultBand band = FrameworkResultBand.builder()
            .id(bandId).frameworkVersionId(versionId).code("B1").label("Basic")
            .description("Stored").order(1).build();
        when(frameworkVersionRepository.findById(versionId)).thenReturn(Optional.of(draftVersion));
        when(frameworkResultBandRepository.findById(bandId)).thenReturn(Optional.of(band));
        when(frameworkResultBandRepository.findByFrameworkVersionId(versionId)).thenReturn(List.of(band));
        return band;
    }

    @Test
    void execute_keepsTheDescriptionWhenItIsNotProvided() {
        FrameworkResultBand band = storedBand();

        useCase.execute(new UpdateFrameworkResultBandCommand(
            frameworkId, versionId, bandId, "B1", "Basic", null, false, 1));

        assertThat(band.getDescription()).isEqualTo("Stored");
    }

    @Test
    void execute_clearsTheDescriptionWhenNullIsProvided() {
        FrameworkResultBand band = storedBand();

        useCase.execute(new UpdateFrameworkResultBandCommand(
            frameworkId, versionId, bandId, "B1", "Basic", null, true, 1));

        assertThat(band.getDescription()).isNull();
    }

    @Test
    void execute_storesTheNormalizedDescriptionWhenATextIsProvided() {
        FrameworkResultBand band = storedBand();

        useCase.execute(new UpdateFrameworkResultBandCommand(
            frameworkId, versionId, bandId, "B1", "Basic", "  New   text ", true, 1));

        assertThat(band.getDescription()).isEqualTo("New text");
    }
}
