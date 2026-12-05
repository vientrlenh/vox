package com.sep.vox.application.port.input.usecase.assessmentitemresponse;

import com.sep.vox.domain.message.AssessmentItemResponseMessages;
import com.sep.vox.domain.model.assessment.AssessmentItemResponse;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.domain.repository.AssessmentItemResponseRepository;

@Service
@RequiredArgsConstructor
public class RecordAnswerTerminationReasonUseCase implements IUseCase<RecordAnswerTerminationReasonUseCase.Command, Void> {

    private final AssessmentItemResponseRepository assessmentItemResponseRepository;

    @Override
    @Transactional
    public Void execute(Command input) {
        AssessmentItemResponse response = assessmentItemResponseRepository.findById(input.answerId())
            .orElseThrow(() -> new ResourceNotFoundException(AssessmentItemResponseMessages.ANSWER_NOT_FOUND_SO_TERMINATION_REASON));
        response.setTerminationReason(input.reason());
        assessmentItemResponseRepository.save(response);
        return null;
    }

    public record Command(UUID answerId, String reason) {
    }
}
