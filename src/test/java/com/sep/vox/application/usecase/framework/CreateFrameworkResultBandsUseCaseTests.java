package com.sep.vox.application.usecase.framework;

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
import com.sep.vox.application.port.input.command.framework.CreateFrameworkResultBandsCommand;
import com.sep.vox.application.port.input.command.framework.CreateFrameworkResultBandsCommand.ResultBandItemCommand;
import com.sep.vox.application.port.input.usecase.framework.CreateFrameworkResultBandsUseCase;
import com.sep.vox.domain.model.framework.FrameworkVersion;
import com.sep.vox.domain.model.framework.FrameworkVersionStatus;
import com.sep.vox.domain.repository.FrameworkResultBandRepository;
import com.sep.vox.domain.repository.FrameworkVersionRepository;
import com.sep.vox.domain.message.FrameworkMessages;
import com.sep.vox.support.MessageTestSupport;

@ExtendWith(MockitoExtension.class)
class CreateFrameworkResultBandsUseCaseTests {

    private final UUID frameworkId = UUID.randomUUID();
    private final UUID versionId = UUID.randomUUID();

    @Mock
    private FrameworkVersionRepository frameworkVersionRepository;

    @Mock
    private FrameworkResultBandRepository frameworkResultBandRepository;

    @InjectMocks
    private CreateFrameworkResultBandsUseCase useCase;

    @Test
    void execute_throwsIllegalStateWhenTheRepositoryReportsADataConflict() {
        FrameworkVersion draftVersion = FrameworkVersion.builder()
            .id(versionId)
            .frameworkId(frameworkId)
            .status(FrameworkVersionStatus.DRAFT)
            .build();
        when(frameworkVersionRepository.findById(versionId)).thenReturn(Optional.of(draftVersion));
        when(frameworkResultBandRepository.findByFrameworkVersionId(versionId)).thenReturn(List.of());
        when(frameworkResultBandRepository.saveAll(any())).thenThrow(new DataConflictException("unique violation", null));
        CreateFrameworkResultBandsCommand command = new CreateFrameworkResultBandsCommand(frameworkId, versionId,
            List.of(new ResultBandItemCommand("B1", "Basic", "Basic level", 1)));

        assertThatThrownBy(() -> useCase.execute(command))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(FrameworkMessages.RESULT_CODE_OR_LABEL_ALREADY_EXISTS.key());
        org.assertj.core.api.Assertions.assertThat(MessageTestSupport.text(FrameworkMessages.RESULT_CODE_OR_LABEL_ALREADY_EXISTS, MessageTestSupport.ENGLISH)).isEqualTo("The result code or label already exists for this version");
        org.assertj.core.api.Assertions.assertThat(MessageTestSupport.text(FrameworkMessages.RESULT_CODE_OR_LABEL_ALREADY_EXISTS, MessageTestSupport.VIETNAMESE)).isEqualTo("M\u00e3 k\u1ebft qu\u1ea3 ho\u1eb7c nh\u00e3n k\u1ebft qu\u1ea3 \u0111\u00e3 t\u1ed3n t\u1ea1i trong phi\u00ean b\u1ea3n n\u00e0y.");
    }
}
