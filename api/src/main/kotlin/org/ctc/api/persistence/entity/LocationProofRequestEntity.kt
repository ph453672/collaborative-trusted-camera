package org.ctc.api.persistence.entity

import jakarta.persistence.*
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "location_proof_request")
open class LocationProofRequestEntity {
    @Id
    @Column(
        name = "id",
        nullable = false,
        columnDefinition = "BINARY(16)"
    )
    open var id: UUID? = null

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "prover_id", nullable = false)
    open var prover: DeviceEntity? = null

    @NotNull
    @Column(name = "requested_timestamp", nullable = false)
    open var requestedTimestamp: Instant? = null

    @NotNull
    @Column(name = "requested_lat", nullable = false)
    open var requestedLat: Double? = null

    @NotNull
    @Column(name = "requested_lon", nullable = false)
    open var requestedLon: Double? = null

    @OneToMany(mappedBy = "request")
    open var locationProofs: MutableSet<LocationProofEntity> = mutableSetOf()
}