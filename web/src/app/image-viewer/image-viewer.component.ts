import { ChangeDetectionStrategy, Component, HostListener, OnInit } from '@angular/core';
import {ActivatedRoute, RouterLink} from '@angular/router';
import {CommonModule} from '@angular/common';
import {ImageService} from '../services/image.service';
import {SceneService} from '../services/scene.service';
import {ImageMapComponent} from "./image-map/image-map.component";
import {SyncLineComponent} from "./sync-line/sync-line.component";
import { ImageMetadata, maxDeviationMs, offsetErrorMs } from "../models/ImageMetadata";
import {environment} from "../../environments/environment";

type Status = 'good' | 'medium' | 'bad';

interface Result {
  status: Status;
  label: string;
  value: string;
}

const STATUS: Status[] = ['good', 'medium', 'bad'];

@Component({
  selector: 'app-image-viewer',
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [CommonModule, RouterLink, ImageMapComponent, SyncLineComponent],
  templateUrl: './image-viewer.component.html',
  styleUrls: ['./image-viewer.component.css'],
})
export class ImageViewerComponent implements OnInit {
  ipfsBase = environment.ipfs.gateway;
  imageHash = '';
  sceneId = '';
  verificationStatus: boolean | undefined;
  showSigInfo = false;
  metadata: ImageMetadata | null = null;

  constructor(
    private route: ActivatedRoute,
    private imageService: ImageService,
    private sceneService: SceneService
  ) {
  }

  async ngOnInit() {
    try {
      this.imageHash = this.route.snapshot.paramMap.get('hash') ?? '';
      this.sceneId = this.route.snapshot.paramMap.get('sceneId') ?? '';
      if (!this.imageHash || !this.sceneId) {
        throw new Error('Missing required parameters');
      }

      const sceneData = await this.sceneService.loadScene(this.sceneId);
      if (!sceneData?.rootCertificate) {
        throw new Error('No root certificate found in scene data');
      }

      this.verificationStatus = await this.imageService.verify(
        this.imageHash,
        sceneData.rootCertificate,
        this.sceneId
      );

      this.metadata = await this.imageService.getImageMetadata(this.imageHash);
    } catch (error) {
      console.error('Initialization error:', error);
      this.verificationStatus = false;
    }
  }

  readonly maxDeviationMs = maxDeviationMs;
  readonly offsetErrorMs = offsetErrorMs;

  syncResult(deviationMs: number): Result {
    const level = environment.score.sync.levels.findIndex(({ max }) => deviationMs <= max);
    return {
      status: STATUS[level],
      label: ['In sync', 'Partially in sync', 'Not in sync'][level],
      value: `${level === 0 ? 'at most' : 'up to'} ${Math.ceil(deviationMs)} ms off`
    };
  }

  nearbyResult(phones: number): Result {
    const level = environment.score.witness.levels.findIndex(({ min }) => phones >= min);
    return {
      status: STATUS[level],
      label: ['Confirmed', 'Partially confirmed', 'Not confirmed'][level],
      value: `${phones || 'no'} nearby ${phones > 1 ? 'phones' : 'phone'}`
    };
  }

  phoneIcons(phones: number): string[] {
    return phones ? Array<string>(phones > 4 ? 3 : phones).fill('smartphone') : ['mobile_off'];
  }

  morePhones(phones: number): string {
    return phones > 4 ? `+${phones - 3}` : '';
  }

  toggleSigInfo(ev: Event) {
    ev.stopPropagation();
    this.showSigInfo = !this.showSigInfo;
  }
}
