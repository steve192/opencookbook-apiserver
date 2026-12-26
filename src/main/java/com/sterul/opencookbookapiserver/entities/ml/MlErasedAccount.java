package com.sterul.opencookbookapiserver.entities.ml;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** An account that is gone and that the machine learning subsystem still has to hear of. */
@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MlErasedAccount {

    @Id
    private Long userId;

    /** Whom the donated scans belong to that stay; null when everything is to be deleted. */
    private String emailAddress;
}
