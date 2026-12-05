package com.sep.vox.application.port.input.usecase.gradelevel;

import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.exception.UnauthorizedException;
import com.sep.vox.application.port.input.query.gradelevel.ViewGradeLevelDetailsQuery;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.dto.GradeLevelDto;
import com.sep.vox.domain.model.gradelevel.GradeLevel;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.GradeLevelRepository;
import com.sep.vox.domain.repository.UserRepository;
import com.sep.vox.domain.message.GradeLevelMessages;

@Service
@RequiredArgsConstructor
public class ViewGradeLevelDetailsUseCase implements IUseCase<ViewGradeLevelDetailsQuery, GradeLevelDto> {

    private final GradeLevelRepository gradeLevelRepository;
    private final UserRepository userRepository;
    private final UserContextPort userContextPort;

    @Override
    @Transactional(readOnly = true)
    public GradeLevelDto execute(ViewGradeLevelDetailsQuery input) {
        UUID currentUserId = userContextPort.getCurrentAuthenticatedUserId();
        if (!userRepository.existsByIdAndStatus(currentUserId, UserStatus.ACTIVE)) {
            throw new UnauthorizedException(GradeLevelMessages.ACCOUNT_DOES_NOT_EXIST_OR_LOCKED);
        }

        GradeLevel gradeLevel = gradeLevelRepository.findById(input.gradeLevelId())
            .orElseThrow(() -> new ResourceNotFoundException(GradeLevelMessages.GRADE_LEVEL_NOT_FOUND));

        return GradeLevelDto.toDto(gradeLevel);
    }
}
