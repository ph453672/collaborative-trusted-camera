package org.ctc.app.witness

enum class WitnessSelection(private val id: String) {
    RANDOM("random") {
        override fun next(visible: List<ProofRequestEntry>, now: Long): ProofRequestEntry? = visible
            .filter { it.nextAttempt <= now }
            .shuffled()
            .minWithOrNull(compareBy({ it.repeated }, { it.attempts }))
    },
    SERVER("server") {
        override fun next(visible: List<ProofRequestEntry>, now: Long): ProofRequestEntry? =
            visible.firstOrNull { it.assignedAt != null }
    };

    abstract fun next(visible: List<ProofRequestEntry>, now: Long): ProofRequestEntry?

    companion object {
        fun of(id: String): WitnessSelection = entries.firstOrNull { it.id == id } ?: RANDOM
    }
}
