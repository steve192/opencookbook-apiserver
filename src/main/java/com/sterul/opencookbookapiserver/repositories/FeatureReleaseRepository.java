package com.sterul.opencookbookapiserver.repositories;

import org.springframework.data.jpa.repository.JpaRepository;

import com.sterul.opencookbookapiserver.entities.features.Feature;
import com.sterul.opencookbookapiserver.entities.features.FeatureRelease;

public interface FeatureReleaseRepository extends JpaRepository<FeatureRelease, Feature> {
}
