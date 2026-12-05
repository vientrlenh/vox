package com.sep.vox.application.port.input.usecase.order;

import com.sep.vox.domain.model.order.Order;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.query.order.ViewOrderDetailsQuery;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.dto.OrderDto;
import com.sep.vox.domain.repository.OrderRepository;
import com.sep.vox.domain.message.OrderMessages;

@Service
@RequiredArgsConstructor
public class ViewOrderDetailsUseCase implements IUseCase<ViewOrderDetailsQuery, OrderDto> {

    private final OrderRepository orderRepository;
    private final UserContextPort userContextPort;

    @Override
    public OrderDto execute(ViewOrderDetailsQuery input) {
        Order order = orderRepository.findById(input.id())
            .orElseThrow(() -> new ResourceNotFoundException(OrderMessages.REQUESTED_ORDER_WAS_NOT_FOUND));
        if (!userContextPort.isSystemAdmin() && !order.getSchoolId().equals(userContextPort.getCurrentSchoolId())) {
            throw new ForbiddenException(OrderMessages.YOU_ARE_NOT_ALLOWED_ACCESS_THIS_ORDER);
        }
        return OrderDto.toDto(order);
    }
    
}
