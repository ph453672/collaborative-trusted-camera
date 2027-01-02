package org.ctc.api.persistence.entity

import org.ctc.api.service.sync.TimeSyncSample
import jakarta.persistence.*
import jakarta.validation.constraints.NotNull
import org.hibernate.annotations.OnDelete
import org.hibernate.annotations.OnDeleteAction
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "time_sync")
open class TimeSyncEntity {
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
    @Column(name = "t1", nullable = false)
    open var t1: Long? = null

    @NotNull
    @Column(name = "t2", nullable = false)
    open var t2: Long? = null

    @NotNull
    @Column(name = "t3", nullable = false)
    open var t3: Long? = null

    @NotNull
    @Column(name = "t4", nullable = false)
    open var t4: Long? = null

    @NotNull
    @Column(name = "clock_offset", nullable = false)
    open var clockOffset: Double? = null

    @NotNull
    @Column(name = "rtt", nullable = false)
    open var rtt: Double? = null

    @NotNull
    @Column(name = "measured_at", nullable = false)
    open var measuredAt: Instant? = null

    companion object {
        fun from(sample: TimeSyncSample, device: DeviceEntity): TimeSyncEntity =
            TimeSyncEntity().apply {
                id = sample.syncId
                this.device = device
                t1 = sample.t1
                t2 = sample.t2
                t3 = sample.t3
                t4 = sample.t4
                clockOffset = sample.offsetMillis
                rtt = sample.rttMillis
                measuredAt = sample.createdAt
            }
    }
}