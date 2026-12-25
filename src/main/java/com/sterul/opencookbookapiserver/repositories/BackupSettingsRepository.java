package com.sterul.opencookbookapiserver.repositories;

import org.springframework.data.jpa.repository.JpaRepository;

import com.sterul.opencookbookapiserver.entities.backup.BackupSettings;

public interface BackupSettingsRepository extends JpaRepository<BackupSettings, Long> {
}
