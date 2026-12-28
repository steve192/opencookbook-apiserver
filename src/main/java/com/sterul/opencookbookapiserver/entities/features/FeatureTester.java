package com.sterul.opencookbookapiserver.entities.features;

import java.io.Serializable;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Somebody chosen to use a feature before everybody can. */
@Entity
@IdClass(FeatureTester.Key.class)
@Data
@NoArgsConstructor
@AllArgsConstructor
public class FeatureTester {

    @Id
    @Enumerated(EnumType.STRING)
    @Column(length = 32)
    private Feature feature;

    @Id
    private Long userId;

    @Column(nullable = false)
    private Instant since;

    public record Key(Feature feature, Long userId) implements Serializable {
    }
}
