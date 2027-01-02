import { Injectable } from '@angular/core';
import { ImageMetadata, maxDeviationMs } from '../models/ImageMetadata';
import { environment } from '../../environments/environment';

type MaxLevel = { max: number; points: number };
type MinLevel = { min: number; points: number };

export type SceneScoreDialogData = {
  grade: string;
  percent: number;
  details: {
    images: number;
    imagePercent: number;
    avgSync: number;
    avgWitness: number;
  };
};

@Injectable({ providedIn: 'root' })
export class ScoringService {
  calculateSceneScore(images: ImageMetadata[]): number {
    if (!images?.length) {
      return 0;
    }

    const sum = images
      .map(img => this.calculateImageScore(img))
      .reduce((a, b) => a + b, 0);

    return 100 * Math.tanh(environment.score.k * sum);
  }

  calculateImageScore(meta: ImageMetadata | null): number {
    const tiMs = meta ? maxDeviationMs(meta) : undefined;
    if (!meta || tiMs === undefined || meta.witnessCount == null) {
      return 0;
    }

    const wi = meta.witnessCount;

    const syncPoints = this.pointsByMax(tiMs, environment.score.sync.levels);
    const witnessPoints = this.pointsByMin(wi, environment.score.witness.levels);

    return Math.sqrt(syncPoints * witnessPoints);
  }

  calculateSceneDetails(images: ImageMetadata[]): SceneScoreDialogData | null {
    if (!images?.length) return null;

    let rawScore = 0;
    let syncSum = 0;
    let witnessSum = 0;

    for (const img of images) {
      const tiMs = img ? maxDeviationMs(img) : undefined;
      if (!img || tiMs === undefined || img.witnessCount == null) continue;

      const wi = img.witnessCount;

      const syncPoints = this.pointsByMax(tiMs, environment.score.sync.levels);
      const witnessPoints = this.pointsByMin(wi, environment.score.witness.levels);

      rawScore += Math.sqrt(syncPoints * witnessPoints);

      syncSum += syncPoints;
      witnessSum += witnessPoints;
    }

    const n = images.length;

    const percent = 100 * Math.tanh(environment.score.k * rawScore);
    const grade = this.getScoreGrade(percent);

    const top = environment.score.grading[0];
    const rawNeededTop = this.requiredRawSumForScore(top.min);
    const maxImagesForBar = Math.max(1, Math.ceil(rawNeededTop));

    const imagePercent = Math.min(100, (n / maxImagesForBar) * 100);

    return {
      grade,
      percent,
      details: {
        images: n,
        imagePercent,
        avgSync: n ? syncSum / n : 0,
        avgWitness: n ? witnessSum / n : 0
      }
    };
  }

  private pointsByMax(value: number, levels: MaxLevel[]): number {
    for (const level of levels) {
      if (value <= level.max) {
        return level.points;
      }
    }
    return 0;
  }

  private pointsByMin(value: number, levels: MinLevel[]): number {
    for (const level of levels) {
      if (value >= level.min) {
        return level.points;
      }
    }
    return 0;
  }

  private getScoreGrade(score0to100: number): string {
    for (const g of environment.score.grading) {
      if (score0to100 >= g.min) {
        return g.grade;
      }
    }
    return environment.score.grading[environment.score.grading.length - 1].grade;
  }

  requiredRawSumForScore(scoreTarget: number): number {
    if (scoreTarget <= 0) return 0;
    if (scoreTarget >= 100) return Infinity;

    const z = scoreTarget / 100;
    return Math.atanh(z) / environment.score.k;
  }
}
