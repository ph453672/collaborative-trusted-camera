package org.ctc.api.persistence.entity

import jakarta.persistence.*
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import java.util.UUID

@Entity
@Table(name = "user")
open class UserEntity {
    @Id
    @Column(
        name = "id",
        nullable = false,
        columnDefinition = "BINARY(16)"
    )
    open var id: UUID? = null

    @Size(max = 255)
    @NotNull
    @Column(name = "display_name", nullable = false)
    open var displayName: String? = null

    @Size(max = 320)
    @Column(name = "email", length = 320)
    open var email: String? = null

    @OneToOne(mappedBy = "user")
    open var device: DeviceEntity? = null
}