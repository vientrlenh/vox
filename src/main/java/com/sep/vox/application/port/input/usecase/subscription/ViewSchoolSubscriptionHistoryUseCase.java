package com.sep.vox.application.port.input.usecase.subscription;

import com.sep.vox.domain.message.SubscriptionMessages;
import java.util.Comparator;
import java.util.List;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.port.input.query.subscription.ViewSchoolSubscriptionHistoryQuery;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.dto.SchoolSubscriptionDto;
import com.sep.vox.domain.model.subscription.SchoolSubscription;
import com.sep.vox.domain.repository.SchoolSubscriptionRepository;

@Service
@RequiredArgsConstructor
public class ViewSchoolSubscriptionHistoryUseCase implements IUseCase<ViewSchoolSubscriptionHistoryQuery, List<SchoolSubscriptionDto>> {

    private final SchoolSubscriptionRepository schoolSubscriptionRepository;
    private final UserContextPort userContextPort;

    @Override
    public List<SchoolSubscriptionDto> execute(ViewSchoolSubscriptionHistoryQuery input) {
        if (!userContextPort.isSystemAdmin() && !input.schoolId().equals(userContextPort.getCurrentSchoolId())) {
            throw new ForbiddenException(SubscriptionMessages.ACCESS_DENIED);
        }
        return schoolSubscriptionRepository.findBySchoolId(input.schoolId()).stream()
            .sorted(Comparator.comparing((SchoolSubscription subscription) -> subscription.getCreatedAt()).reversed())
            .map(SchoolSubscriptionDto::toDto)
            .toList();
    }
}
