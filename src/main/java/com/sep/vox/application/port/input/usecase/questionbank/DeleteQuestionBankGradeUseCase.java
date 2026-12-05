package com.sep.vox.application.port.input.usecase.questionbank;

import com.sep.vox.domain.message.QuestionBankMessages;
import com.sep.vox.domain.model.question.QuestionBank;
import com.sep.vox.domain.model.question.QuestionBankGrade;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.command.questionbank.DeleteQuestionBankGradeCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.model.question.QuestionBankOwnerType;
import com.sep.vox.domain.repository.QuestionBankGradeRepository;
import com.sep.vox.domain.repository.QuestionBankRepository;
import com.sep.vox.domain.repository.SchoolUserRepository;

@Service
@RequiredArgsConstructor
public class DeleteQuestionBankGradeUseCase implements IUseCase<DeleteQuestionBankGradeCommand, Void> {

    private final QuestionBankRepository questionBankRepository;
    private final QuestionBankGradeRepository questionBankGradeRepository;
    private final SchoolUserRepository schoolUserRepository;
    private final UserContextPort userContextPort;

    @Override
    @Transactional
    public Void execute(DeleteQuestionBankGradeCommand input) {
        UUID currentUserId = userContextPort.getCurrentAuthenticatedUserId();
        UUID currentSchoolId = schoolUserRepository.findByUserId(currentUserId)
            .map(schoolUser -> schoolUser.getSchoolId())
            .orElse(null);

        QuestionBank questionBank = questionBankRepository.findById(input.questionBankId())
            .orElseThrow(() -> new ResourceNotFoundException(QuestionBankMessages.QUESTION_BANK_NOT_FOUND));

        validateAccess(questionBank.getOwnerType(), questionBank.getSchoolId(), currentSchoolId);

        QuestionBankGrade grade = questionBankGradeRepository.findById(input.gradeRowId())
            .orElseThrow(() -> new ResourceNotFoundException(QuestionBankMessages.ATTACHED_GRADE_LEVEL_NOT_FOUND));
        if (!grade.getQuestionBankId().equals(questionBank.getId())) {
            throw new ResourceNotFoundException(QuestionBankMessages.ATTACHED_GRADE_LEVEL_NOT_FOUND);
        }

        questionBankGradeRepository.deleteById(grade.getId());
        return null;
    }

    private void validateAccess(QuestionBankOwnerType ownerType, UUID schoolId, UUID currentSchoolId) {
        if (ownerType == QuestionBankOwnerType.SYSTEM) {
            if (!userContextPort.isSystemAdmin()) {
                throw new ForbiddenException(QuestionBankMessages.ACCESS_DENIED);
            }
            return;
        }
        if (currentSchoolId == null || !currentSchoolId.equals(schoolId)) {
            throw new ForbiddenException(QuestionBankMessages.ACCESS_DENIED);
        }
    }
}
