package org.ctc.api.persistence.entity

import jakarta.persistence.*
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import org.hibernate.annotations.OnDelete
import org.hibernate.annotations.OnDeleteAction
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "device_challenge")
open class DeviceChallengeEntity {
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
    @JoinColumn(name = "device_id", nullable = false)
    open var device: DeviceEntity? = null

    @NotNull
    @Column(name = "expires_at", nullable = false)
    open var expiresAt: Instant? = null

    @Size(max = 32)
    @NotNull
    @Column(name = "nonce", nullable = false, length = 32)
    open var nonce: String? = null
}