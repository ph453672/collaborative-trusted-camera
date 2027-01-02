CREATE TABLE `location_proof_attempt`
(
    `id`                BINARY(16)   NOT NULL,
    `request_id`        BINARY(16)   NULL,
    `submitter_user_id` BINARY(16)   NOT NULL,
    `prover_user_id`    BINARY(16)   NULL,
    `witness_user_id`   BINARY(16)   NULL,
    `average_rtt`       DOUBLE       NULL,
    `distance_m`        DOUBLE       NULL,
    `accepted`          BOOLEAN      NOT NULL,
    `reason`            VARCHAR(255) NULL,
    `submitted_at`      DATETIME(6)  NOT NULL,

    PRIMARY KEY (`id`),
    KEY `idx_lpa_submitted_at` (`submitted_at`),
    KEY `idx_lpa_request` (`request_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
