package com.sep.vox.application.port.input.usecase.question;

import com.sep.vox.domain.message.QuestionMessages;
import com.sep.vox.domain.model.question.Question;
import com.sep.vox.domain.model.question.QuestionBank;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.command.question.DeleteQuestionCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.application.query.repository.UserRoleQueryRepository;
import com.sep.vox.application.response.input.question.DeleteQuestionResponse;
import com.sep.vox.domain.model.question.QuestionBankOwnerType;
import com.sep.vox.domain.model.question.QuestionStatus;
import com.sep.vox.domain.repository.QuestionBankRepository;
import com.sep.vox.domain.repository.QuestionRepository;
import com.sep.vox.domain.repository.SchoolUserRepository;

@Service
@RequiredArgsConstructor
public class DeleteQuestionUseCase implements IUseCase<DeleteQuestionCommand, DeleteQuestionResponse> {

    private final QuestionRepository questionRepository;
    private final QuestionBankRepository questionBankRepository;
    private final SchoolUserRepository schoolUserRepository;
    private final UserRoleQueryRepository userRoleQueryRepository;
    private final UserContextPort userContextPort;

    @Override
    @Transactional
    public DeleteQuestionResponse execute(DeleteQuestionCommand input) {
        UUID currentUserId = userContextPort.getCurrentAuthenticatedUserId();

        Question question = questionRepository.findById(input.questionId())
            .orElseThrow(() -> new ResourceNotFoundException(QuestionMessages.QUESTION_NOT_FOUND));
        QuestionBank bank = questionBankRepository.findById(question.getQuestionBankId())
            .orElseThrow(() -> new ResourceNotFoundException(QuestionMessages.QUESTION_BANK_NOT_FOUND));

        boolean owner = question.isCreatedBy(currentUserId);
        boolean usedInAssessment = questionRepository.existsUsedInAssessment(question.getId());

        if (owner && question.getStatus() == QuestionStatus.DRAFT && !usedInAssessment) {
            questionRepository.deleteById(question.getId());
            return new DeleteQuestionResponse(true, false);
        }

        requireDeletePermission(bank, currentUserId);

        return archiveOrDelete(question, usedInAssessment);
    }

    private DeleteQuestionResponse archiveOrDelete(Question question, boolean usedInAssessment) {
        if (usedInAssessment) {
            question.setStatus(QuestionStatus.ARCHIVED);
            questionRepository.save(question);
            return new DeleteQuestionResponse(false, true);
        }

        questionRepository.deleteById(question.getId());
        return new DeleteQuestionResponse(true, false);
    }

    private void requireDeletePermission(QuestionBank bank, UUID currentUserId) {
        UUID currentSchoolId = schoolUserRepository.findByUserId(currentUserId)
            .map(schoolUser -> schoolUser.getSchoolId())
            .orElse(null);
        boolean schoolAdmin = !userContextPort.isSystemAdmin()
            && userRoleQueryRepository.findByUserIdWithRoleInfo(currentUserId).stream()
                .anyMatch(role -> "SCHOOL_ADMIN".equals(role.roleCode()));
        boolean systemAdminOnSystemBank = userContextPort.isSystemAdmin()
            && bank.getOwnerType() == QuestionBankOwnerType.SYSTEM;
        boolean schoolAdminOnSchoolBank = bank.getOwnerType() == QuestionBankOwnerType.SCHOOL
            && schoolAdmin
            && currentSchoolId != null
            && currentSchoolId.equals(bank.getSchoolId());
        if (!systemAdminOnSystemBank && !schoolAdminOnSchoolBank) {
            throw new ForbiddenException(QuestionMessages.ACCESS_DENIED);
        }
    }
}
