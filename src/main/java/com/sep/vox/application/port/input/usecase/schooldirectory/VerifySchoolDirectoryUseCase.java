package com.sep.vox.application.port.input.usecase.schooldirectory;

import com.sep.vox.domain.model.school.SchoolDirectory;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.command.schooldirectory.VerifySchoolDirectoryCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.domain.repository.SchoolDirectoryRepository;
import com.sep.vox.domain.message.SchoolDirectoryMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;

@Service
@RequiredArgsConstructor
public class VerifySchoolDirectoryUseCase implements IUseCase<VerifySchoolDirectoryCommand, UUID>{

    private final SchoolDirectoryRepository schoolDirectoryRepository;

    @Override
    @Transactional
    public UUID execute(VerifySchoolDirectoryCommand input) {
        SchoolDirectory directory = schoolDirectoryRepository.findById(input.id())
            .orElseThrow(() -> new ResourceNotFoundException(SchoolDirectoryMessages.SCHOOL_DIRECTORY_ENTRY_NOT_FOUND));

        if (directory.isVerified()) {
            throw new LocalizedIllegalArgumentException(SchoolDirectoryMessages.SCHOOL_DIRECTORY_ENTRY_ALREADY_VERIFIED);
        }

        directory.verify();
        SchoolDirectory updated = schoolDirectoryRepository.save(directory);
        return updated.getId();
    }

}
