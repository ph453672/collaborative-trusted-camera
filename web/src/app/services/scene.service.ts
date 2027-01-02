import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';
import { SceneRegistryService, StoredScene } from './scene-registry.service';
import { environment } from '../../environments/environment';

interface SceneMetadata {
  ipfsHash: string;
  timestamp: number;
}

export interface SceneSummary {
  id: string;
  name: string;
  timestamp: string;
  images: string[];
}

interface SceneData {
  images?: string[];
  rootCertificate?: string;
  [key: string]: any;
}

@Injectable({ providedIn: 'root' })
export class SceneService {
  constructor(private http: HttpClient, private registry: SceneRegistryService) {}

  public async loadRecentScenes(count = 12): Promise<SceneSummary[]> {
    const stored = await this.registry.findLatest(count);
    const scenes = await Promise.all(stored.map(scene => this.loadSummary(scene).catch(() => undefined)));
    return scenes.filter(scene => scene !== undefined);
  }

  private async loadSummary({ uuid, ipfsRootHash }: StoredScene): Promise<SceneSummary | undefined> {
    const scene = await this.getSceneContent(ipfsRootHash);
    if (!scene.images?.length) return undefined;
    return { id: uuid, name: scene['name'], timestamp: scene['timestamp'], images: scene.images };
  }

  public async loadScene(uuid: string): Promise<SceneData> {
    try {
      const { ipfsHash } = await this.getSceneMetadata(uuid);
      return this.getSceneContent(ipfsHash);
    } catch (error) {
      console.error('Failed to load scene:', error);
      throw new Error('Failed to load scene data');
    }
  }

  public async getSceneMetadata(uuid: string): Promise<SceneMetadata> {
    try {
      return await this.registry.getScene(uuid);
    } catch (error) {
      console.error('Blockchain access failed:', error);
      throw new Error('Could not fetch scene metadata from blockchain');
    }
  }

  public async getSceneContent(ipfsHash: string): Promise<SceneData> {
    try {
      const url = `${environment.ipfs.gateway}${ipfsHash}`;
      return await firstValueFrom(this.http.get<SceneData>(url));
    } catch (error) {
      console.error('IPFS access failed:', error);
      throw new Error('Could not fetch scene content from IPFS');
    }
  }
}
