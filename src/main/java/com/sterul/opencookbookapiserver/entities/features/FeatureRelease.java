package com.sterul.opencookbookapiserver.entities.features;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Who has a feature. One without a row is nobody's, so an instance sees nothing of an unfinished feature. */
@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
public class FeatureRelease {

    @Id
    @Enumerated(EnumType.STRING)
    @Column(length = 32)
    private Feature feature;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private FeatureAudience audience;
}
