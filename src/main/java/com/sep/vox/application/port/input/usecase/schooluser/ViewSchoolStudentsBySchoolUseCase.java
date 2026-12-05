package com.sep.vox.application.port.input.usecase.schooluser;

import com.sep.vox.domain.model.user.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.query.schooluser.ViewSchoolStudentsBySchoolQuery;
import com.sep.vox.application.port.input.query.schooluser.ViewSchoolUsersBySchoolQuery;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.domain.common.PageResult;
import com.sep.vox.domain.dto.SchoolUserDto;
import com.sep.vox.domain.model.user.SchoolRoleCodes;
import com.sep.vox.domain.repository.RoleRepository;
import com.sep.vox.domain.message.SchoolUserMessages;

@Service
@RequiredArgsConstructor
public class ViewSchoolStudentsBySchoolUseCase implements IUseCase<ViewSchoolStudentsBySchoolQuery, PageResult<SchoolUserDto>> {

    private final RoleRepository roleRepository;
    private final ViewSchoolUsersBySchoolUseCase viewSchoolUsersBySchoolUseCase;

    @Override
    @Transactional(readOnly = true)
    public PageResult<SchoolUserDto> execute(ViewSchoolStudentsBySchoolQuery input) {
        Role role = roleRepository.findByCode(SchoolRoleCodes.STUDENT)
            .orElseThrow(() -> new ResourceNotFoundException(SchoolUserMessages.STUDENT_ROLE_NOT_FOUND));

        return viewSchoolUsersBySchoolUseCase.execute(new ViewSchoolUsersBySchoolQuery(
            input.schoolId(),
            input.page(),
            input.size(),
            input.search(),
            role.getId(),
            input.status()
        ));
    }
}
