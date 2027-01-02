package org.ctc.api.persistence.entity

import jakarta.persistence.*
import jakarta.validation.constraints.NotNull
import org.hibernate.annotations.OnDelete
import org.hibernate.annotations.OnDeleteAction
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "image", uniqueConstraints = [UniqueConstraint(name = "uq_image_scene_device", columnNames = ["scene_id", "device_id"])])
open class ImageEntity {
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
    @JoinColumn(name = "scene_id", nullable = false)
    open var scene: SceneEntity? = null

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "device_id", nullable = false)
    open var device: DeviceEntity? = null

    @NotNull
    @Column(name = "uploaded_at", nullable = false)
    open var uploadedAt: Instant? = null

    @Lob
    @NotNull
    @Column(name = "data", nullable = false, columnDefinition = "LONGBLOB")
    open var data: ByteArray? = null
}