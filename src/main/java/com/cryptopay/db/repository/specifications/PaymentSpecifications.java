package com.cryptopay.db.repository.specifications;

import com.cryptopay.db.entity.Payment;
import com.cryptopay.db.enums.PaymentStatus;
import com.cryptopay.dto.payment.filter.PaymentFilter;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.domain.Specification;

/** Filters for {@code POST /payments/filter}. Every method returns "no condition" for an empty value. */
public final class PaymentSpecifications {

    private PaymentSpecifications() {}

    public static Specification<Payment> notDeleted() {
        return (root, query, cb) -> cb.isFalse(root.get("deleted"));
    }

    /** Mandatory: a merchant sees only its own payments. */
    public static Specification<Payment> byMerchantId(Long merchantId) {
        return (root, query, cb) -> cb.equal(root.get("merchant").get("id"), merchantId);
    }

    public static Specification<Payment> byClientId(String clientId) {
        return (root, query, cb) -> {
            if (clientId == null || clientId.isBlank()) {
                return cb.conjunction();
            }
            return cb.equal(root.get("clientId"), clientId);
        };
    }

    public static Specification<Payment> byStatuses(List<PaymentStatus> statuses) {
        return (root, query, cb) -> {
            if (statuses == null || statuses.isEmpty()) {
                return cb.conjunction();
            }
            return root.get("status").in(statuses);
        };
    }

    public static Specification<Payment> byCreatedAtRange(Instant from, Instant to) {
        return (root, query, cb) -> {
            if (from == null && to == null) {
                return cb.conjunction();
            }
            if (from != null && to != null) {
                return cb.between(root.get("createdAt"), from, to);
            }
            if (from != null) {
                return cb.greaterThanOrEqualTo(root.get("createdAt"), from);
            }
            return cb.lessThanOrEqualTo(root.get("createdAt"), to);
        };
    }

    public static Specification<Payment> filterBy(Long merchantId, PaymentFilter filter) {
        Specification<Payment> spec = notDeleted().and(byMerchantId(merchantId));
        if (filter == null) {
            return spec;
        }
        return spec.and(byClientId(filter.getClientId()))
                .and(byStatuses(filter.getStatuses()))
                .and(byCreatedAtRange(filter.getCreatedAtFrom(), filter.getCreatedAtTo()));
    }
}
