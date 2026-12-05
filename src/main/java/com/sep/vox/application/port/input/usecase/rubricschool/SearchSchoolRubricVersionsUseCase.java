package com.sep.vox.application.port.input.usecase.rubricschool;

import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.exception.UnauthorizedException;
import com.sep.vox.application.port.input.query.rubricschool.SearchSchoolRubricVersionsQuery;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.common.PageResult;
import com.sep.vox.domain.dto.RubricVersionDto;
import com.sep.vox.domain.mapper.RubricVersionDtoMapper;
import com.sep.vox.domain.model.rubric.Rubric;
import com.sep.vox.domain.model.rubric.RubricOwnerType;
import com.sep.vox.domain.model.rubric.RubricVersion;
import com.sep.vox.domain.model.school.School;
import com.sep.vox.domain.model.school.SchoolUser;
import com.sep.vox.domain.model.user.User;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.RubricRepository;
import com.sep.vox.domain.repository.RubricVersionRepository;
import com.sep.vox.domain.repository.SchoolRepository;
import com.sep.vox.domain.repository.SchoolUserRepository;
import com.sep.vox.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;
import com.sep.vox.domain.message.RubricSchoolMessages;

@Service
@RequiredArgsConstructor
public class SearchSchoolRubricVersionsUseCase implements IUseCase<SearchSchoolRubricVersionsQuery, PageResult<RubricVersionDto>> {

    private final RubricVersionRepository rubricVersionRepository;
    private final RubricRepository rubricRepository;
    private final UserContextPort userContextPort;
    private final UserRepository userRepository;
    private final SchoolUserRepository schoolUserRepository;
    private final SchoolRepository schoolRepository;

    @Override
    @Transactional(readOnly = true)
    public PageResult<RubricVersionDto> execute(SearchSchoolRubricVersionsQuery query) {
        requireActiveSchoolMember(query.schoolId());
        requireSchoolOwnedRubric(query);

        // Shared repository function fetches the version list.
        PageResult<RubricVersion> pageResult = rubricVersionRepository.searchRubricVersions(
                query.rubricId(),
                query.keyword(),
                query.status() == null ? null : query.status().name(),
                query.page(),
                query.size()
        );
        return new PageResult<>(
                pageResult.content().stream()
                        .map(RubricVersionDtoMapper::toRubricVersionDto)
                        .toList(),
                pageResult.page(),
                pageResult.size(),
                pageResult.totalElements(),
                pageResult.totalPages()
        );
    }

    private void requireActiveSchoolMember(UUID schoolId) {
        UUID currentUserId = userContextPort.getCurrentAuthenticatedUserId();
        User currentUser = userRepository.findById(currentUserId)
                .orElseThrow(() -> new UnauthorizedException(RubricSchoolMessages.ACCOUNT_NOT_FOUND));
        if (currentUser.getStatus() != UserStatus.ACTIVE) {
            throw new UnauthorizedException(RubricSchoolMessages.YOUR_ACCOUNT_HAS_BEEN_LOCKED);
        }

        // Security checkpoint 1: the School Admin must belong to this school.
        SchoolUser schoolUser = schoolUserRepository.findByUserId(currentUserId)
                .orElseThrow(() -> new ForbiddenException(RubricSchoolMessages.YOUR_ACCOUNT_NOT_LINKED_ANY_SCHOOL));
        if (!schoolUser.getSchoolId().equals(schoolId)) {
            throw new ForbiddenException(RubricSchoolMessages.SECURITY_YOU_NOT_ALLOWED_SEARCH_RUBRICS);
        }

        // Security checkpoint 2: the school must be active.
        School school = schoolRepository.findById(schoolId)
                .orElseThrow(() -> new ResourceNotFoundException(RubricSchoolMessages.SCHOOL_NOT_FOUND));
        if (!school.isActive()) {
            throw new ForbiddenException(RubricSchoolMessages.ACTION_DENIED_SCHOOL_DISABLED);
        }
    }

    // Security checkpoint 3: the Rubric must belong to the school.
    private void requireSchoolOwnedRubric(SearchSchoolRubricVersionsQuery query) {
        Rubric rubric = rubricRepository.findById(query.rubricId())
                .orElseThrow(() -> new ResourceNotFoundException(RubricSchoolMessages.REQUESTED_RUBRIC_NOT_FOUND));
        if (rubric.getOwnerType() != RubricOwnerType.SCHOOL || rubric.getSchoolId() == null || !rubric.getSchoolId().equals(query.schoolId())) {
            throw new ForbiddenException(RubricSchoolMessages.SECURITY_RUBRIC_DOES_NOT_BELONG_YOUR);
        }
    }
}