package org.ctc.api.persistence.entity

import jakarta.persistence.*
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import org.hibernate.annotations.OnDelete
import org.hibernate.annotations.OnDeleteAction
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "location_proof")
open class LocationProofEntity {
    @Id
    @Column(
        name = "id",
        nullable = false,
        columnDefinition = "BINARY(16)"
    )
    open var id: UUID? = null

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @JoinColumn(name = "request_id", nullable = false)
    open var request: LocationProofRequestEntity? = null

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "witness_id", nullable = false)
    open var witness: DeviceEntity? = null

    @NotNull
    @Column(name = "verified_lat", nullable = false)
    open var verifiedLat: Double? = null

    @NotNull
    @Column(name = "verified_lon", nullable = false)
    open var verifiedLon: Double? = null

    @NotNull
    @Column(name = "average_rtt", nullable = false)
    open var medianRtt: Double? = null

    @NotNull
    @Column(name = "proof_timestamp", nullable = false)
    open var proofTimestamp: Instant? = null
}