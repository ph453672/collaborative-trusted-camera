package org.ctc.api.persistence.entity

import jakarta.persistence.*
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import org.hibernate.annotations.OnDelete
import org.hibernate.annotations.OnDeleteAction
import java.util.UUID
import kotlin.uuid.Uuid

@Entity
@Table(name = "device")
open class DeviceEntity {
    @Id
    @Column(
        name = "id",
        nullable = false,
        columnDefinition = "BINARY(16)"
    )
    open var id: UUID? = null

    @NotNull
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @JoinColumn(name = "user_id", nullable = false)
    open var user: UserEntity? = null

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "group_id", nullable = true)
    open var group: GroupEntity? = null

    @NotNull
    @Column(name = "public_key", nullable = false)
    open var publicKey: ByteArray? = null

    @NotNull
    @Column(name = "attestation", nullable = false)
    open var attestation: ByteArray? = null

    @NotNull
    @Column(name = "certificate", nullable = false)
    open var certificate: ByteArray? = null
}