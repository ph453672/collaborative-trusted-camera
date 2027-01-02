package org.ctc.api.persistence.entity

import jakarta.persistence.*
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import java.util.UUID

@Entity
@Table(name = "`group`")
open class GroupEntity {
    @Id
    @Column(
        name = "id",
        nullable = false,
        columnDefinition = "BINARY(16)"
    )
    open var id: UUID? = null

    @Size(max = 255)
    @NotNull
    @Column(name = "name", nullable = false)
    open var name: String? = null

    @Lob
    @Column(name = "description")
    open var description: String? = null

    @NotNull
    @Column(name = "lat", nullable = false)
    open var lat: Double? = null

    @NotNull
    @Column(name = "lon", nullable = false)
    open var lon: Double? = null
}