package com.sanvimasale.store.auth.repository;

import com.sanvimasale.store.auth.entity.LoginActivity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface LoginActivityRepository extends JpaRepository<LoginActivity, UUID> {
}
