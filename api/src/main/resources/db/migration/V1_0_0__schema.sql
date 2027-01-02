-- cc.`group` definition
CREATE TABLE `group`
(
    `id`          BINARY(16)                                                    NOT NULL,
    `name`        VARCHAR(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL,
    `description` TEXT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci,
    `lat`         DOUBLE                                                        NOT NULL,
    `lon`         DOUBLE                                                        NOT NULL,
    PRIMARY KEY (`id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;


-- cc.`user` definition
CREATE TABLE `user`
(
    `id`           BINARY(16)                              NOT NULL,
    `display_name` VARCHAR(255) COLLATE utf8mb4_unicode_ci NOT NULL,
    `email`        VARCHAR(320) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uniq_user_email` (`email`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;


-- cc.device definition
CREATE TABLE `device`
(
    `id`          BINARY(16) NOT NULL,
    `user_id`     BINARY(16) NOT NULL,
    `group_id`    BINARY(16) NULL,
    `public_key`  BLOB       NOT NULL,
    `attestation` BLOB       NOT NULL,
    `certificate` BLOB       NOT NULL,

    PRIMARY KEY (`id`),
    UNIQUE KEY `uq_device_user` (`user_id`),
    KEY `idx_device_group` (`group_id`),

    CONSTRAINT `fk_device_group`
        FOREIGN KEY (`group_id`)
            REFERENCES `group` (`id`)
            ON DELETE SET NULL
            ON UPDATE RESTRICT,

    CONSTRAINT `fk_device_user`
        FOREIGN KEY (`user_id`)
            REFERENCES `user` (`id`)
            ON DELETE CASCADE
            ON UPDATE RESTRICT
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

-- cc.device_challenge definition
CREATE TABLE `device_challenge`
(
    `id`         BINARY(16)    NOT NULL,
    `device_id`  BINARY(16)    NOT NULL,
    `expires_at` DATETIME(6)   NOT NULL,
    `nonce`      VARBINARY(32) NOT NULL,

    PRIMARY KEY (`id`),
    UNIQUE KEY `uq_challenge_nonce` (`nonce`),
    KEY `idx_challenge_device` (`device_id`),
    KEY `idx_challenge_expires_at` (`expires_at`),

    CONSTRAINT `fk_challenge_device`
        FOREIGN KEY (`device_id`)
            REFERENCES `device` (`id`)
            ON DELETE CASCADE
            ON UPDATE RESTRICT
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

-- cc.location_proof_request definition
CREATE TABLE `location_proof_request`
(
    `id`                  BINARY(16)  NOT NULL,
    `prover_id`           BINARY(16)  NOT NULL,
    `requested_timestamp` DATETIME(6) NOT NULL,
    `requested_lat`       DOUBLE      NOT NULL,
    `requested_lon`       DOUBLE      NOT NULL,

    PRIMARY KEY (`id`),
    KEY `idx_lpr_prover` (`prover_id`),

    CONSTRAINT `fk_lpr_prover_device`
        FOREIGN KEY (`prover_id`)
            REFERENCES `device` (`id`)
            ON DELETE RESTRICT
            ON UPDATE RESTRICT
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;


-- cc.scene definition
CREATE TABLE `scene`
(
    `id`        BINARY(16)  NOT NULL,
    `group_id`  BINARY(16)  NOT NULL,
    `timestamp` DATETIME(6) NOT NULL,
    `finalized` TINYINT(1)  NOT NULL DEFAULT '0',

    PRIMARY KEY (`id`),
    KEY `idx_scene_group` (`group_id`),

    CONSTRAINT `fk_scene_group`
        FOREIGN KEY (`group_id`)
            REFERENCES `group` (`id`)
            ON DELETE CASCADE
            ON UPDATE RESTRICT
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;


-- cc.time_sync definition
CREATE TABLE `time_sync`
(
    `id`           BINARY(16)  NOT NULL,
    `device_id`    BINARY(16)  NOT NULL,
    `t1`           BIGINT      NOT NULL,
    `t2`           BIGINT      NOT NULL,
    `t3`           BIGINT      NOT NULL,
    `t4`           BIGINT      NOT NULL,
    `clock_offset` DOUBLE      NOT NULL,
    `rtt`          DOUBLE      NOT NULL,
    `measured_at`  DATETIME(6) NOT NULL,

    PRIMARY KEY (`id`),
    KEY `idx_tss_device` (`device_id`),

    CONSTRAINT `fk_tss_device`
        FOREIGN KEY (`device_id`)
            REFERENCES `device` (`id`)
            ON DELETE CASCADE
            ON UPDATE RESTRICT
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;


-- cc.capture_context definition
CREATE TABLE `capture_context`
(
    `id`                       BINARY(16)  NOT NULL,
    `device_id`                BINARY(16)  NOT NULL,
    `scene_id`                 BINARY(16)  NOT NULL,
    `expected_local_timestamp` DATETIME(6) NOT NULL,
    `clock_offset`             DOUBLE DEFAULT NULL,
    `rtt`                      DOUBLE DEFAULT NULL,

    PRIMARY KEY (`id`),
    KEY `idx_cc_device` (`device_id`),
    KEY `idx_cc_scene` (`scene_id`),

    CONSTRAINT `fk_cc_device`
        FOREIGN KEY (`device_id`)
            REFERENCES `device` (`id`)
            ON DELETE CASCADE
            ON UPDATE RESTRICT,

    CONSTRAINT `fk_cc_scene`
        FOREIGN KEY (`scene_id`)
            REFERENCES `scene` (`id`)
            ON DELETE CASCADE
            ON UPDATE RESTRICT
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;


-- cc.image definition
CREATE TABLE `image`
(
    `id`          BINARY(16)  NOT NULL,
    `scene_id`    BINARY(16)  NOT NULL,
    `device_id`   BINARY(16)  NOT NULL,
    `uploaded_at` DATETIME(6) NOT NULL,
    `data`        LONGBLOB    NOT NULL,

    PRIMARY KEY (`id`),
    KEY `idx_image_scene` (`scene_id`),
    KEY `idx_image_device` (`device_id`),
    KEY `idx_image_uploaded_at` (`uploaded_at`),

    CONSTRAINT `fk_image_device`
        FOREIGN KEY (`device_id`)
            REFERENCES `device` (`id`)
            ON DELETE RESTRICT
            ON UPDATE RESTRICT,

    CONSTRAINT `fk_image_scene`
        FOREIGN KEY (`scene_id`)
            REFERENCES `scene` (`id`)
            ON DELETE CASCADE
            ON UPDATE RESTRICT
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;


-- cc.location_proof definition
CREATE TABLE `location_proof`
(
    `id`              BINARY(16)  NOT NULL,
    `request_id`      BINARY(16)  NOT NULL,
    `witness_id`      BINARY(16)  NOT NULL,
    `verified_lat`    DOUBLE      NOT NULL,
    `verified_lon`    DOUBLE      NOT NULL,
    `average_rtt`     DOUBLE      NOT NULL,
    `proof_timestamp` DATETIME(6) NOT NULL,

    PRIMARY KEY (`id`),
    KEY `idx_lp_request` (`request_id`),
    KEY `idx_lp_witness` (`witness_id`),

    CONSTRAINT `fk_lp_request`
        FOREIGN KEY (`request_id`)
            REFERENCES `location_proof_request` (`id`)
            ON DELETE CASCADE
            ON UPDATE RESTRICT,

    CONSTRAINT `fk_lp_witness_device`
        FOREIGN KEY (`witness_id`)
            REFERENCES `device` (`id`)
            ON DELETE RESTRICT
            ON UPDATE RESTRICT
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
