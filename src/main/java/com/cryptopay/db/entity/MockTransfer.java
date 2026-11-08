package com.cryptopay.db.entity;

import com.cryptopay.db.entity.base.BaseEntity;
import com.cryptopay.db.enums.Currency;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Comment;

@Entity
@Table(name = "mock_transfers")
@Comment("Mock wallet transfers, confirmed immediately")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MockTransfer extends BaseEntity {

    @Column(name = "tx_id", nullable = false, unique = true, length = 128)
    private String txId;

    @Column(name = "from_wallet", nullable = false)
    private String fromWallet;

    @Column(name = "to_wallet", nullable = false)
    private String toWallet;

    @Column(nullable = false, precision = 38, scale = 18)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Currency currency;

    @Column(nullable = false)
    private String reference;
}
