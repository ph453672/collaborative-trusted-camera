export function maxDeviationMs(meta: ImageMetadata): number | undefined {
  if (meta.imageDeltaTime == null || meta.syncDelayMs == null) return undefined;
  return Math.abs(meta.imageDeltaTime) + offsetErrorMs(meta)!;
}

export function offsetErrorMs(meta: ImageMetadata): number | undefined {
  return meta.syncDelayMs == null ? undefined : Math.max(0, meta.syncDelayMs) / 2;
}

export interface ImageMetadata {
  deviceId?: string;
  system?: string;
  targetTime?: Date;
  imageClientTime?: Date;
  imageServerTime?: Date;
  imageDeltaTime?: number;
  uploadedAt?: Date;

  syncOffsetMs?: number;
  syncDelayMs?: number;

  lat?: number;
  lon?: number;
  witnessCount?: number;
}
