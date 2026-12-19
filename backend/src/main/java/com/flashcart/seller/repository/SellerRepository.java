package com.flashcart.seller.repository;

import com.flashcart.seller.entity.Seller;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface SellerRepository extends JpaRepository<Seller, Long> {
    Optional<Seller> findByUser_Id(Long userId);
}