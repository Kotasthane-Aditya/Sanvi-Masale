package com.veda.store.auth.repository;

import com.veda.store.auth.entity.LoginActivity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface LoginActivityRepository extends JpaRepository<LoginActivity, UUID> {
}
