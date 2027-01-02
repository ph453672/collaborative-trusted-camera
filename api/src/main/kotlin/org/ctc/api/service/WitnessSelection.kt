package org.ctc.api.service

import java.util.UUID

interface WitnessSelection {
    fun requestCreated(prover: UUID, proofId: UUID, lat: Double, lon: Double)

    fun accepts(prover: UUID, witness: UUID): Boolean
}
