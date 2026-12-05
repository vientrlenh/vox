package com.sep.vox.application.port.input.usecase.framework;

import com.sep.vox.domain.model.framework.FrameworkVersion;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.query.framework.ViewFrameworkVersionDetailsQuery;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.domain.dto.FrameworkVersionDto;
import com.sep.vox.domain.mapper.FrameworkVersionDtoMapper;
import com.sep.vox.domain.model.framework.FrameworkVersionStatus;
import com.sep.vox.domain.repository.FrameworkVersionRepository;
import com.sep.vox.domain.message.FrameworkMessages;

@Service
@RequiredArgsConstructor
public class ViewSchoolFrameworkVersionDetailsUseCase implements IUseCase<ViewFrameworkVersionDetailsQuery, FrameworkVersionDto> {

    private final FrameworkVersionRepository frameworkVersionRepository;

    @Override
    @Transactional(readOnly = true)
    public FrameworkVersionDto execute(ViewFrameworkVersionDetailsQuery input) {
        FrameworkVersion version = frameworkVersionRepository.findById(input.versionId())
                .orElseThrow(() -> new ResourceNotFoundException(FrameworkMessages.FRAMEWORK_VERSION_NOT_FOUND));
        if (version.getStatus() != FrameworkVersionStatus.PUBLISHED) {
            throw new ResourceNotFoundException(FrameworkMessages.FRAMEWORK_VERSION_NOT_FOUND);
        }

        return FrameworkVersionDtoMapper.toDto(version);
    }
}
