DELETE later
FROM `image` later
         JOIN `image` earlier
              ON earlier.scene_id = later.scene_id
                  AND earlier.device_id = later.device_id
                  AND (earlier.uploaded_at < later.uploaded_at
                      OR (earlier.uploaded_at = later.uploaded_at AND earlier.id < later.id));

ALTER TABLE `image`
    ADD UNIQUE KEY `uq_image_scene_device` (`scene_id`, `device_id`);
