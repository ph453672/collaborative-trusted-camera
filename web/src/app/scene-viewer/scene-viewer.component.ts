import { ChangeDetectionStrategy, Component, OnInit, inject } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { CommonModule, DatePipe } from '@angular/common';
import { HttpClient, HttpParams } from '@angular/common/http';
import {firstValueFrom} from 'rxjs';
import { SceneService } from '../services/scene.service';
import { SceneMapComponent } from './scene-map/scene-map.component';
import {ImageMetadata} from "../models/ImageMetadata";
import {ScoringService} from "../services/score.service";
import {ImageService} from "../services/image.service";
import {ScoreDetailsDialogComponent} from "./score-details-dialog/score-details-dialog.component";
import {MatDialog} from "@angular/material/dialog";
import {environment} from "../../environments/environment";

@Component({
  selector: 'app-scene-viewer',
  changeDetection: ChangeDetectionStrategy.Eager,
  templateUrl: './scene-viewer.component.html',
  styleUrls: ['./scene-viewer.component.css'],
  imports: [
    CommonModule,
    DatePipe,
    RouterLink,
    SceneMapComponent,
    SceneMapComponent
  ]
})
export class SceneViewerComponent implements OnInit {
  ipfsBase = environment.ipfs.gateway;
  uuid = '';
  resultJson: any = null;
  error: string | null = null;
  loading = false;
  placeName?: string;
  score: number | null = null;
  private scorePromise: Promise<number> | null = null;
  sceneDetails: any | null = null;

  constructor(
    private http: HttpClient,
    private route: ActivatedRoute,
    private imageService: ImageService,
    private sceneService: SceneService,
    private scoringService : ScoringService,
    private dialog: MatDialog
  ) {}

  ngOnInit(): void {
    const routeUuid = this.route.snapshot.paramMap.get('uuid');
    if (routeUuid) {
      this.uuid = routeUuid;
      this.loadScene();
    }
  }

  async loadScene() {
    this.loading = true;
    this.error = null;
    this.resultJson = null;
    this.score = null;
    this.scorePromise = null;

    try {
      const { ipfsHash } = await this.sceneService.getSceneMetadata(this.uuid);
      const sceneData = await this.sceneService.getSceneContent(ipfsHash);

      this.resultJson = { uuid: this.uuid, ipfsHash, sceneData };

      const lat = sceneData["lat"];
      const lon = sceneData["lon"];
      if (typeof lat === 'number' && typeof lon === 'number') {
        await this.resolvePlaceName(lat, lon);
      }
      void this.getTotalSceneScore().then(v => this.score = v);
    } catch (err: any) {
      this.error = err.message ?? 'Failed to load the scene';
    } finally {
      this.loading = false;
    }
  }

  async getTotalSceneScore(): Promise<number> {
    if (this.score !== null) {
      return this.score;
    }

    if (this.scorePromise) {
      return this.scorePromise;
    }

    const imageHashes: string[] = this.resultJson?.sceneData?.images ?? [];

    this.scorePromise = (async () => {
      if (!imageHashes.length) {
        return 0;
      }

      const metadataList: ImageMetadata[] = await Promise.all(
        imageHashes.map(h => this.imageService.getImageMetadata(h))
      );

      this.score = this.scoringService.calculateSceneScore(metadataList);
      this.sceneDetails = this.scoringService.calculateSceneDetails(metadataList);

      return this.score;
    })().finally(() => {
      this.scorePromise = null;
    });

    return this.scorePromise;
  }

  openScoreDetails() {
    if (this.sceneDetails) {
      this.dialog.open(ScoreDetailsDialogComponent, {
        width: '450px',
        data: this.sceneDetails
      });
    }
  }

  private async resolvePlaceName(lat: number, lon: number) {
    try {
      const params = new HttpParams()
        .set('lat', String(lat))
        .set('lon', String(lon))
        .set('format', 'jsonv2');

      const res = await firstValueFrom(
        this.http.get<any>('https://nominatim.openstreetmap.org/reverse', {
          params,
          headers: { 'Accept-Language': 'en' }
        })
      );

      const a = res?.address ?? {};
      this.placeName = a.city || a.town || a.village || a.hamlet || a.suburb || a.county || a.state || res?.display_name || undefined;
    } catch {
      this.placeName = undefined;
    }
  }
}
