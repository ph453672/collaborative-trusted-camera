import { Injectable } from '@angular/core';
import { Context, createC2pa, Reader } from '@contentauth/c2pa-web';
import { createC2pa as createLegacyC2pa } from 'c2pa';
import { firstValueFrom } from 'rxjs';
import { HttpClient } from '@angular/common/http';
import { ImageMetadata } from '../models/ImageMetadata';
import { environment } from '../../environments/environment';

const CLIENT_LABELS = ['org.ctc.app', 'custom.client.metadata'];
const SERVER_LABELS = ['org.ctc.api', 'custom.server.metadata'];

interface Assertion {
  label: string;
  data: any;
}

interface C2paResult {
  manifests: Assertion[][];
  valid: boolean;
}

interface DeviceAttestation {
  verified_boot?: boolean;
}

@Injectable({ providedIn: 'root' })
export class ImageService {

  private c2pa?: ReturnType<typeof createC2pa>;
  private legacyC2pa?: ReturnType<typeof createLegacyC2pa>;

  constructor(private http: HttpClient) {}

  private async read(imageHash: string, rootCertificate?: string): Promise<C2paResult> {
    const imageUrl = this.getIpfsUrl(imageHash);
    const image = await firstValueFrom(this.http.get(imageUrl, { responseType: 'blob' }));
    return await this.readCurrent(image, rootCertificate) ?? await this.readLegacy(imageUrl, rootCertificate);
  }

  private async readCurrent(image: Blob, rootCertificate?: string): Promise<C2paResult | null> {
    this.c2pa ??= createC2pa({ wasmSrc: new URL('c2pa/c2pa_bg.wasm', document.baseURI).href });
    const context = new Context({
      verify: { verifyTrust: !!rootCertificate },
      ...(rootCertificate ? { trust: { trustAnchors: rootCertificate } } : {})
    });

    const reader = await Reader.fromBlob(await this.c2pa, 'image/jpeg', image, context);
    if (!reader) return null;
    try {
      const store = await reader.manifestStore();
      const manifests = Object.values(store.manifests ?? {})
        .map(manifest => (manifest.assertions ?? []) as Assertion[]);
      if (!manifests.length) return null;
      return { manifests, valid: store.validation_state === 'Trusted' && manifests.length === 2 };
    } finally {
      await reader.free();
    }
  }

  // The current library can not decode the labels used before December 2026, the old one misses changes in new photos.
  private async readLegacy(imageUrl: string, rootCertificate?: string): Promise<C2paResult> {
    const { version, cdnBase } = environment.c2pa;
    this.legacyC2pa ??= createLegacyC2pa({
      wasmSrc: `${cdnBase}@${version}/dist/assets/wasm/toolkit_bg.wasm`,
      workerSrc: `${cdnBase}@${version}/dist/c2pa.worker.min.js`
    });

    const { manifestStore } = await (await this.legacyC2pa).read(imageUrl, rootCertificate ? {
      settings: {
        trust: { trustAnchors: rootCertificate, allowedList: rootCertificate },
        verify: { verifyTrust: true }
      }
    } : undefined);
    if (!manifestStore) return { manifests: [], valid: false };

    const manifests = Object.values(manifestStore.manifests)
      .map(manifest => manifest.assertions.data as Assertion[]);
    const isLegacy = manifests.flat().some(({ label }) => label.startsWith('custom.'));
    const problems = manifestStore.validationStatus.filter(({ code }) => code !== 'signingCredential.untrusted');
    return { manifests, valid: isLegacy && problems.length === 0 };
  }

  public getIpfsUrl(hash: string): string {
    if (!hash) throw new Error('IPFS hash is required');
    return `${environment.ipfs.gateway}${hash}`;
  }

  public async loadText(url: string): Promise<string> {
    return firstValueFrom(
      this.http.get(url, { responseType: 'text' as const })
    );
  }

  public async verify(
    imageHash: string,
    rootCertificateHash: string,
    sceneId: string
  ): Promise<boolean> {
    try {
      const rootCertificate = await this.loadText(this.getIpfsUrl(rootCertificateHash));
      const { manifests, valid } = await this.read(imageHash, rootCertificate);
      const signedSceneId = this.firstFromAssertion(manifests, CLIENT_LABELS, ({ data }) => data?.scene_id?.toString());
      return valid && signedSceneId?.toLowerCase() === sceneId.toLowerCase();
    } catch (error) {
      console.error('Verification failed:', {
        imageHash,
        rootCertificateHash,
        error
      });
      return false;
    }
  }

  public async getExifCoordinates(
    imageHash: string
  ): Promise<{ lat: number; lon: number; createdAt?: Date } | null> {
    try {
      return this.exifCoordinates((await this.read(imageHash)).manifests);
    } catch (e) {
      console.error('Error reading EXIF:', e);
      return null;
    }
  }

  private exifCoordinates(manifests: Assertion[][]): { lat: number; lon: number; createdAt?: Date } | null {
    for (const manifest of manifests) {
      const exifAssertion = manifest.find(a => a.label === 'stds.exif');
      if (!exifAssertion) continue;

      const exif = exifAssertion.data as {
        'exif:GPSLatitude'?: string;
        'exif:GPSLongitude'?: string;
        'exif:DateTimeOriginal'?: string;
      };

      if (exif['exif:GPSLatitude'] && exif['exif:GPSLongitude']) {
        return {
          lat: Number(exif['exif:GPSLatitude']),
          lon: Number(exif['exif:GPSLongitude']),
          createdAt: exif['exif:DateTimeOriginal']
            ? new Date(exif['exif:DateTimeOriginal'])
            : undefined
        };
      }
    }
    return null;
  }

  public async getImageMetadata(imageHash: string): Promise<ImageMetadata> {
    const { manifests } = await this.read(imageHash);
    const out: ImageMetadata = {};

    const exif = this.exifCoordinates(manifests);
    if (exif) {
      out.lat = exif.lat;
      out.lon = exif.lon;
      out.imageClientTime = exif.createdAt;
    }

    out.deviceId = this.firstFromAssertion(
      manifests,
      CLIENT_LABELS,
      ({ data }) => data?.device_id?.toString()
    );

    const attestation = this.firstFromAssertion<{ value: DeviceAttestation | null }>(
      manifests,
      SERVER_LABELS,
      ({ data }) => data && 'device_attestation' in data ? { value: data.device_attestation } : undefined
    );
    if (attestation) out.system = attestation.value?.verified_boot ? 'Verified' : 'Not verified';

    out.uploadedAt = this.firstFromAssertion(
      manifests,
      SERVER_LABELS,
      ({ data }) => this.parseDate(data?.upload_time)
    );

    out.witnessCount =
      this.firstFromAssertion(
        manifests,
        SERVER_LABELS,
        ({ data }) => Array.isArray(data?.witnesses) ? data.witnesses.length : 0
      ) ?? 0;

    const sync = this.firstFromAssertion(
      manifests,
      SERVER_LABELS,
      ({ data }) => data?.synchronisation
    );

    if (sync) {
      const offset = Number(sync.offset_ms);
      const delay  = Number(sync.delay_ms);
      if (!Number.isNaN(offset)) out.syncOffsetMs = offset;
      if (sync.delay_ms != null && !Number.isNaN(delay)) out.syncDelayMs = delay;
    }

    const capture = this.firstFromAssertion(
      manifests,
      SERVER_LABELS,
      ({ data }) => data?.capture_time
    );

    if (capture) {
      out.targetTime = this.parseDate(capture.scene_time);
      out.imageServerTime = this.parseDate(capture.image_server_time);
      out.imageClientTime ??= this.parseDate(capture.image_client_time);
      const delta = Number(capture.scene_image_delta_ms);
      if (!Number.isNaN(delta)) out.imageDeltaTime = delta;
    }

    return out;
  }

  private getAssertionData(manifest: Assertion[], labels: string[]) {
    return manifest.find(({ label }) => labels.includes(label))?.data;
  }

  private parseDate(v: unknown): Date | undefined {
    if (!v) return undefined;
    const d = new Date(String(v));
    return isNaN(d.getTime()) ? undefined : d;
  }

  private firstFromAssertion<T>(
    manifests: Assertion[][],
    labels: string[],
    pick: (ctx: { data: any }) => T | undefined
  ): T | undefined {
    for (const manifest of manifests) {
      const data = this.getAssertionData(manifest, labels);
      if (data !== undefined) {
        const val = pick({ data });
        if (val !== undefined) return val;
      }
    }
    return undefined;
  }
}
