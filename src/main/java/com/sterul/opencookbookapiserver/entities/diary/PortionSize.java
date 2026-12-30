package com.sterul.opencookbookapiserver.entities.diary;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** How people usually have a product. */
@Embeddable
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PortionSize {

    @Enumerated(EnumType.STRING)
    @Column(name = "portion_kind", length = 16)
    private PortionKind kind;

    /** Of one, in the unit of the product; null for a kind without a size. */
    @Column(name = "portion_amount")
    private Float amount;
}
