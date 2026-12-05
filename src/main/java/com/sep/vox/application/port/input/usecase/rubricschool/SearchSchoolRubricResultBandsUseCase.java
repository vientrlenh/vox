package com.sep.vox.application.port.input.usecase.rubricschool;

import com.sep.vox.application.exception.*;
import com.sep.vox.application.port.input.query.rubricschool.SearchSchoolRubricResultBandsQuery;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.common.PageResult;
import com.sep.vox.domain.dto.RubricResultBandDto;
import com.sep.vox.domain.mapper.RubricResultBandDtoMapper;
import com.sep.vox.domain.model.rubric.Rubric;
import com.sep.vox.domain.model.rubric.RubricOwnerType;
import com.sep.vox.domain.model.rubric.RubricResultBand;
import com.sep.vox.domain.model.rubric.RubricVersion;
import com.sep.vox.domain.model.school.School;
import com.sep.vox.domain.model.school.SchoolUser;
import com.sep.vox.domain.model.user.User;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;
import com.sep.vox.domain.message.RubricSchoolMessages;

@Service
@RequiredArgsConstructor
public class SearchSchoolRubricResultBandsUseCase implements IUseCase<SearchSchoolRubricResultBandsQuery, PageResult<RubricResultBandDto>> {

    private final RubricResultBandRepository rubricResultBandRepository;
    private final RubricVersionRepository rubricVersionRepository;
    private final RubricRepository rubricRepository;
    private final UserContextPort userContextPort;
    private final UserRepository userRepository;
    private final SchoolUserRepository schoolUserRepository;
    private final SchoolRepository schoolRepository;

    @Override
    @Transactional(readOnly = true)
    public PageResult<RubricResultBandDto> execute(SearchSchoolRubricResultBandsQuery query) {
        requireActiveSchoolMember(query.schoolId());
        requireSchoolOwnedVersion(query);

        PageResult<RubricResultBand> pageResult = rubricResultBandRepository.searchRubricResultBands(query.versionId(), query.keyword(), query.page(), query.size());
        return new PageResult<>(
                pageResult.content()
                        .stream()
                        .map(RubricResultBandDtoMapper::toDto)
                        .toList(),
                pageResult.page(), pageResult.size(), pageResult.totalElements(), pageResult.totalPages()
        );
    }

    private void requireActiveSchoolMember(UUID schoolId) {
        UUID currentUserId = userContextPort.getCurrentAuthenticatedUserId();
        User currentUser = userRepository.findById(currentUserId).orElseThrow(() -> new UnauthorizedException(RubricSchoolMessages.ACCOUNT_DOES_NOT_EXIST));
        if (currentUser.getStatus() != UserStatus.ACTIVE) throw new UnauthorizedException(RubricSchoolMessages.ACCOUNT_LOCKED);
        SchoolUser schoolUser = schoolUserRepository.findByUserId(currentUserId).orElseThrow(() -> new ForbiddenException(RubricSchoolMessages.DOES_NOT_BELONG_ANY_SCHOOL));
        if (!schoolUser.getSchoolId().equals(schoolId))
            throw new ForbiddenException(RubricSchoolMessages.SECURITY_VIOLATION_ANOTHER_SCHOOL);
        School school = schoolRepository.findById(schoolId).orElseThrow(() -> new ResourceNotFoundException(RubricSchoolMessages.SCHOOL_NOT_FOUND));
        if (!school.isActive()) throw new ForbiddenException(RubricSchoolMessages.SCHOOL_LOCKED);
    }

    private void requireSchoolOwnedVersion(SearchSchoolRubricResultBandsQuery query) {
        RubricVersion version = rubricVersionRepository.findById(query.versionId()).orElseThrow(() -> new ResourceNotFoundException(RubricSchoolMessages.VERSION_NOT_FOUND));
        Rubric rubric = rubricRepository.findById(version.getRubricId()).orElseThrow(() -> new ResourceNotFoundException(RubricSchoolMessages.RUBRIC_NOT_FOUND));
        if (rubric.getOwnerType() != RubricOwnerType.SCHOOL || rubric.getSchoolId() == null || !rubric.getSchoolId().equals(query.schoolId())) {
            throw new ForbiddenException(RubricSchoolMessages.SECURITY_RESULT_BAND_DOES_NOT_BELONG);
        }
    }
}