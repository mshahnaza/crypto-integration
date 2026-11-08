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
@Table(name = "mock_wallets")
@Comment("Mock wallet balances; CHECK (balance >= 0) forbids overdraft")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MockWallet extends BaseEntity {

    @Column(name = "wallet_ref", nullable = false, unique = true)
    private String walletRef;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Currency currency;

    @Column(nullable = false, precision = 38, scale = 18)
    private BigDecimal balance;
}
