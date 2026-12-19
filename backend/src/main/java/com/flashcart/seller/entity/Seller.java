package com.flashcart.seller.entity;

import com.flashcart.user.entity.User;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "sellers")
@Getter @Setter @NoArgsConstructor
public class Seller {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Column(name = "shop_name", nullable = false, length = 100)
    private String shopName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SellerStatus status = SellerStatus.PENDING;
}
