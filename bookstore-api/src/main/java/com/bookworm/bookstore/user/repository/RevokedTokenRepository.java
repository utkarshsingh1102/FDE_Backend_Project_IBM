package com.bookworm.bookstore.user.repository;

import com.bookworm.bookstore.user.domain.RevokedToken;

import org.springframework.data.jpa.repository.JpaRepository;

public interface RevokedTokenRepository extends JpaRepository<RevokedToken, String> {
}
