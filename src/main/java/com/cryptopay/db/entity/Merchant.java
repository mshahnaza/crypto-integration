package com.cryptopay.db.entity;

import com.cryptopay.db.entity.base.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Comment;

@Entity
@Table(name = "merchants")
@Comment("Services that call the API (X-API-Key)")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Merchant extends BaseEntity {

    @Column(nullable = false, unique = true)
    private String name;

    @Column(name = "api_key_hash", nullable = false, unique = true, length = 64)
    private String apiKeyHash;

    @Column(name = "wallet_ref", nullable = false)
    private String walletRef;

    @Column(nullable = false)
    @Builder.Default
    private boolean active = true;
}
