package org.ctc.app.scene

import java.time.Instant
import java.util.UUID

enum class SceneState { PUBLISHING, DELAYED, UNREACHABLE, NOT_FOUND, PUBLISHED, LOADED }

data class SceneEntry(val id: UUID, val state: SceneState, val time: Instant?, val scene: SceneData?)
