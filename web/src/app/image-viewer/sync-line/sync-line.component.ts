import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { environment } from '../../../environments/environment';

const PHOTO_SIZE = 8;
const [ALLOWED_MS, PARTIAL_MS] = environment.score.sync.levels.map(({ max }) => max);
const SCALE_MS = 1.12 * PARTIAL_MS;

@Component({
  selector: 'app-sync-line',
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './sync-line.component.html',
  styleUrl: './sync-line.component.css'
})
export class SyncLineComponent {
  readonly deviationMs = input.required<number>();
  readonly errorMs = input.required<number>();

  readonly allowed = 100 * ALLOWED_MS / SCALE_MS;
  readonly width = computed(() => Math.min(100, 100 * this.errorMs() / SCALE_MS));
  readonly center = computed(() => 50 + 50 * this.deviationMs() / SCALE_MS);
  readonly size = `${PHOTO_SIZE}px`;
}
