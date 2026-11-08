package com.cryptopay.mapper;

import com.cryptopay.db.entity.Payment;
import com.cryptopay.db.entity.PaymentStatusHistory;
import com.cryptopay.dto.payment.response.PagePaymentResponse;
import com.cryptopay.dto.payment.response.PaymentHistoryResponse;
import com.cryptopay.dto.payment.response.PaymentResponse;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;
import org.springframework.data.domain.Page;

/** Entity -> response DTO. No business logic and no database access here. */
@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface PaymentMapper {

    @Mapping(target = "statusMessage", expression = "java(statusMessage(payment))")
    @Mapping(
            target = "amount",
            expression = "java(payment.getCurrency().normalize(payment.getAmount()).toPlainString())")
    @Mapping(target = "history", ignore = true)
    PaymentResponse toResponse(Payment payment);

    @Mapping(target = "changedAt", source = "createdAt")
    PaymentHistoryResponse toHistoryResponse(PaymentStatusHistory history);

    List<PaymentHistoryResponse> toHistoryResponses(List<PaymentStatusHistory> history);

    /** A single payment with its full status history. */
    default PaymentResponse toResponse(Payment payment, List<PaymentStatusHistory> history) {
        PaymentResponse response = toResponse(payment);
        response.setHistory(toHistoryResponses(history));
        return response;
    }

    default PagePaymentResponse toPageResponse(Page<Payment> page) {
        PagePaymentResponse response = new PagePaymentResponse();
        response.setContent(page.getContent().stream().map(this::toResponse).toList());
        response.setTotalElements(page.getTotalElements());
        response.setTotalPages(page.getTotalPages());
        response.setPage(page.getNumber() + 1); // 0-based -> 1-based
        response.setSize(page.getSize());
        return response;
    }

    default String statusMessage(Payment payment) {
        return payment.getFailureCode() != null
                ? payment.getFailureCode().getDescription()
                : payment.getStatus().getDescription();
    }
}
