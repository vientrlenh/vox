package com.sep.vox.application.port.input.usecase.assessmentpolicyteacher;

import com.sep.vox.domain.message.AssessmentPolicyTeacherMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;
import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.exception.UnauthorizedException;
import com.sep.vox.application.port.input.query.assessmentpolicyteacher.ViewTeacherAssessmentPoliciesQuery;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.common.PageResult;
import com.sep.vox.domain.dto.AssessmentPolicyDto;
import com.sep.vox.domain.mapper.AssessmentPolicyDtoMapper;
import com.sep.vox.domain.model.assessmentpolicy.AssessmentPolicy;
import com.sep.vox.domain.model.assessmentpolicy.AssessmentPolicyStatus;
import com.sep.vox.domain.model.school.School;
import com.sep.vox.domain.model.school.SchoolUser;
import com.sep.vox.domain.model.user.User;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.AssessmentPolicyRepository;
import com.sep.vox.domain.repository.SchoolRepository;
import com.sep.vox.domain.repository.SchoolUserRepository;
import com.sep.vox.domain.repository.UserRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ViewTeacherAssessmentPoliciesUseCase implements IUseCase<ViewTeacherAssessmentPoliciesQuery, PageResult<AssessmentPolicyDto>> {

    private final AssessmentPolicyRepository assessmentPolicyRepository;
    private final UserRepository userRepository;
    private final UserContextPort userContextPort;
    private final SchoolRepository schoolRepository;
    private final SchoolUserRepository schoolUserRepository;

    @Override
    @Transactional(readOnly = true)
    public PageResult<AssessmentPolicyDto> execute(ViewTeacherAssessmentPoliciesQuery query) {
        UUID schoolId = requireActiveSchoolOfCaller();

        if (query.effectiveFrom() != null && query.effectiveTo() != null && query.effectiveFrom().isAfter(query.effectiveTo())) {
            throw new LocalizedIllegalArgumentException(AssessmentPolicyTeacherMessages.EFFECTIVEFROM_EFFECTIVETO_PERIOD_INVALID);
        }

        // A Teacher may only see PUBLISHED policies
        PageResult<AssessmentPolicy> policyPage = assessmentPolicyRepository.findAllBySchoolId(schoolId, AssessmentPolicyStatus.PUBLISHED.name(),
                query.languageId(), query.rubricVersionId(), query.effectiveFrom(), query.effectiveTo(), query.page(), query.size());
        return AssessmentPolicyDtoMapper.toDtoPage(policyPage);
    }

    /** The Teacher's school is derived from SchoolUser (a schoolId is never accepted from the client). */
    private UUID requireActiveSchoolOfCaller() {
        UUID currentUserId = userContextPort.getCurrentAuthenticatedUserId();
        User currentUser = userRepository.findById(currentUserId)
                .orElseThrow(() -> new UnauthorizedException(AssessmentPolicyTeacherMessages.ACCOUNT_DOES_NOT_EXIST));
        if (currentUser.getStatus() != UserStatus.ACTIVE) {
            throw new UnauthorizedException(AssessmentPolicyTeacherMessages.ACCOUNT_LOCKED);
        }

        SchoolUser schoolUser = schoolUserRepository.findByUserId(currentUserId)
                .orElseThrow(() -> new ForbiddenException(AssessmentPolicyTeacherMessages.YOUR_ACCOUNT_NOT_LINKED_ANY_SCHOOL));

        School school = schoolRepository.findById(schoolUser.getSchoolId())
                .orElseThrow(() -> new ResourceNotFoundException(AssessmentPolicyTeacherMessages.SCHOOL_NOT_FOUND));
        if (!school.isActive()) {
            throw new ForbiddenException(AssessmentPolicyTeacherMessages.ACTION_DENIED_SCHOOL_HAS_BEEN_DEACTIVATED);
        }
        return schoolUser.getSchoolId();
    }
}
