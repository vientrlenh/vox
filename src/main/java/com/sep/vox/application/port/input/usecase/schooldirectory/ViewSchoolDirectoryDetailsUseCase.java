package com.sep.vox.application.port.input.usecase.schooldirectory;

import com.sep.vox.domain.model.school.SchoolDirectory;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.query.schooldirectory.ViewSchoolDirectoryDetailsQuery;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.domain.dto.SchoolDirectoryDto;
import com.sep.vox.domain.mapper.SchoolDirectoryDtoMapper;
import com.sep.vox.domain.repository.SchoolDirectoryRepository;
import com.sep.vox.domain.message.SchoolDirectoryMessages;

@Service
@RequiredArgsConstructor
public class ViewSchoolDirectoryDetailsUseCase implements IUseCase<ViewSchoolDirectoryDetailsQuery, SchoolDirectoryDto>{

    private final SchoolDirectoryRepository schoolDirectoryRepository;

    @Override
    @Transactional(readOnly = true)
    public SchoolDirectoryDto execute(ViewSchoolDirectoryDetailsQuery input) {
        SchoolDirectory directory = schoolDirectoryRepository.findById(input.id()).orElseThrow(() -> new ResourceNotFoundException(SchoolDirectoryMessages.REQUESTED_SCHOOL_DIRECTORY_ENTRY_WAS_NOT));
        return SchoolDirectoryDtoMapper.toSchoolDirectoryDto(directory);
    }
    
}
