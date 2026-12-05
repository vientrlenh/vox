package com.sep.vox.application.port.input.usecase.schooldirectory;


import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.common.StringNormalization;
import com.sep.vox.application.exception.ResourceDuplicatedException;
import com.sep.vox.application.port.input.command.schooldirectory.CreateSchoolDirectoryCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.response.input.schooldirectory.CreateSchoolDirectoryResponse;
import com.sep.vox.domain.model.school.SchoolDirectory;
import com.sep.vox.domain.repository.SchoolDirectoryRepository;
import com.sep.vox.domain.message.SchoolDirectoryMessages;

@Service
@RequiredArgsConstructor
public class CreateSchoolDirectoryUseCase implements IUseCase<CreateSchoolDirectoryCommand, CreateSchoolDirectoryResponse> {

    private final SchoolDirectoryRepository schoolDirectoryRepository;

    @Override
    @Transactional
    public CreateSchoolDirectoryResponse execute(CreateSchoolDirectoryCommand input) {
        CreateSchoolDirectoryCommand command = normalize(input);

        if (schoolDirectoryRepository.existsByCode(command.code())) {
            throw new ResourceDuplicatedException(SchoolDirectoryMessages.SCHOOL_CODE_ALREADY_EXISTS_SYSTEM_DIRECTORY);
        }

        SchoolDirectory directory = SchoolDirectory.createByAdmin(
            command.code(), 
            command.name(), 
            command.provinceCode(), 
            command.provinceName(), 
            command.districtName(), 
            command.domain(), 
            command.address()
        );
        SchoolDirectory saved = schoolDirectoryRepository.save(directory);
        return new CreateSchoolDirectoryResponse(saved.getId());
    }
    

    private CreateSchoolDirectoryCommand normalize(CreateSchoolDirectoryCommand input) {
        return new CreateSchoolDirectoryCommand(
            StringNormalization.normalizeCode(input.code()), 
            StringNormalization.trimAndCollapseSpaces(input.name()), 
            StringNormalization.normalizeCode(input.provinceCode()), 
            StringNormalization.trimAndCollapseSpaces(input.provinceName()), 
            StringNormalization.trimAndCollapseSpaces(input.districtName()), 
            StringNormalization.normalizeDomain(input.domain()), 
            StringNormalization.trimAndCollapseSpaces(input.address())
        );
    }
}
