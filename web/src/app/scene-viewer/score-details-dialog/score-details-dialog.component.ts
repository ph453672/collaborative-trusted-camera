import { ChangeDetectionStrategy, Component, Inject } from '@angular/core';
import {
  MAT_DIALOG_DATA,
  MatDialogActions,
  MatDialogClose,
  MatDialogContent,
  MatDialogTitle
} from '@angular/material/dialog';
import {MatButton} from "@angular/material/button";
import {DecimalPipe} from "@angular/common";
import {MatProgressBar} from "@angular/material/progress-bar";


@Component({
  selector: 'app-score-details-dialog',
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [
    MatDialogContent,
    MatDialogActions,
    MatButton,
    MatDialogClose,
    MatDialogTitle,
    DecimalPipe,
    MatProgressBar
  ],
  templateUrl: './score-details-dialog.component.html',
  styleUrl: './score-details-dialog.component.css'
})
export class ScoreDetailsDialogComponent {
  constructor(@Inject(MAT_DIALOG_DATA) public data: any) {}
}
