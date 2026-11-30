package com.queueease.repo;

import com.queueease.domain.OrgSettings;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SettingsRepository extends JpaRepository<OrgSettings, Long> {
}
