import { Routes } from '@angular/router';
import { LayoutComponent } from './layout/layout.component';
import { SceneListComponent } from './scene-list/scene-list.component';
import { SceneViewerComponent } from './scene-viewer/scene-viewer.component';
import { ImageViewerComponent } from './image-viewer/image-viewer.component';

export const routes: Routes = [
  {
    path: '',
    component: LayoutComponent,
    children: [
      { path: '', component: SceneListComponent, pathMatch: 'full' },
      { path: 'scene/:uuid', component: SceneViewerComponent },
      { path: 'scene/:sceneId/picture/:hash', component: ImageViewerComponent },
    ],
  },
];
