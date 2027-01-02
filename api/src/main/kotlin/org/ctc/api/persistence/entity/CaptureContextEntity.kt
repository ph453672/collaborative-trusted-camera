package org.ctc.api.persistence.entity

import jakarta.persistence.*
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import org.hibernate.annotations.OnDelete
import org.hibernate.annotations.OnDeleteAction
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "capture_context")
open class CaptureContextEntity {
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
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @JoinColumn(name = "scene_id", nullable = false)
    open var scene: SceneEntity? = null

    @NotNull
    @Column(name = "expected_local_timestamp", nullable = false)
    open var expectedLocalTimestamp: Instant? = null

    @Column(name = "clock_offset")
    open var clockOffset: Double? = null

    @Column(name = "rtt")
    open var rtt: Double? = null
}