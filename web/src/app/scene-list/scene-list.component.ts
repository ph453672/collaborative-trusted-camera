import { ChangeDetectionStrategy, Component, OnInit } from '@angular/core';
import { CommonModule, DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { SceneService, SceneSummary } from '../services/scene.service';
import { environment } from '../../environments/environment';

@Component({
  selector: 'app-scene-list',
  changeDetection: ChangeDetectionStrategy.Eager,
  templateUrl: './scene-list.component.html',
  styleUrls: ['./scene-list.component.css'],
  imports: [CommonModule, DatePipe, RouterLink]
})
export class SceneListComponent implements OnInit {
  ipfsBase = environment.ipfs.gateway;
  scenes: SceneSummary[] = [];
  loading = true;
  failed = false;

  constructor(private sceneService: SceneService) {}

  async ngOnInit() {
    try {
      this.scenes = await this.sceneService.loadRecentScenes();
    } catch {
      this.failed = true;
    } finally {
      this.loading = false;
    }
  }
}
