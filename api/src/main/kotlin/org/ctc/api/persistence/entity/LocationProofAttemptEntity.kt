package org.ctc.api.persistence.entity

import jakarta.persistence.*
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "location_proof_attempt")
open class LocationProofAttemptEntity {
    @Id
    @Column(name = "id", nullable = false, columnDefinition = "BINARY(16)")
    open var id: UUID? = null

    @Column(name = "request_id", columnDefinition = "BINARY(16)")
    open var requestId: UUID? = null

    @Column(name = "submitter_user_id", nullable = false, columnDefinition = "BINARY(16)")
    open var submitterUserId: UUID? = null

    @Column(name = "prover_user_id", columnDefinition = "BINARY(16)")
    open var proverUserId: UUID? = null

    @Column(name = "witness_user_id", columnDefinition = "BINARY(16)")
    open var witnessUserId: UUID? = null

    @Column(name = "average_rtt")
    open var medianRtt: Double? = null

    @Column(name = "distance_m")
    open var distanceMeters: Double? = null

    @Column(name = "accepted", nullable = false)
    open var accepted: Boolean = false

    @Column(name = "reason", length = 255)
    open var reason: String? = null

    @Column(name = "submitted_at", nullable = false)
    open var submittedAt: Instant? = null
}
