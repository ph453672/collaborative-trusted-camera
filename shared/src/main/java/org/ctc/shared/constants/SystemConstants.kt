package org.ctc.shared.constants

object SystemConstants {
    // Also in openapi.yaml, application.yml, environment.ts and cc-realm.json
    const val BASE_URL = "https://ctc.example.org"

    const val SYNCHRONIZER_MAX_SYNC_RTT = 2000L
    const val SYNCHRONIZER_MAX_DRIFT_PPM = 50.0

    const val COORDINATOR_CAPTURE_TIME_OFFSET = 3000L

    const val VERIFIER_WITNESSES_PER_PROVER = 5
    const val VERIFIER_CHALLENGE_SIZE = 2
    const val VERIFIER_CHALLENGE_ROUNDS = VERIFIER_CHALLENGE_SIZE * 8

    const val VERIFIER_MAX_MEDIAN_PROOF_RTT = 35.0
    const val VERIFIER_MAX_WITNESS_DISTANCE = 200
    const val VERIFIER_PROOF_VALIDITY_DURATION = 5 * 60 * 1000L

    const val AGGREGATOR_UPLOAD_ACCEPTANCE_WINDOW = 60 * 1000L
    const val AGGREGATOR_FINALIZER_INTERVAL = 5_000L

    const val CA_CHALLENGE_VALIDITY_DURATION = 5 * 60 * 1000L

    const val SCORER_K_FACTOR = 0.2
    const val SCORER_SYNC_FULL_MS = 250L
    const val SCORER_SYNC_PARTIAL_MS = 500L
    const val SCORE_CLASS_A_THRESHOLD = 80.0
    const val SCORE_CLASS_B_THRESHOLD = 60.0
    const val SCORE_CLASS_C_THRESHOLD = 40.0
    const val SCORE_CLASS_D_THRESHOLD = 20.0
}

