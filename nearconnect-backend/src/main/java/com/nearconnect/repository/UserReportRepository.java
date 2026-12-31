package com.nearconnect.repository;

import com.nearconnect.domain.UserReportEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface UserReportRepository extends JpaRepository<UserReportEntity, UUID> {
}
