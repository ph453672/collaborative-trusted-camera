import { ChangeDetectionStrategy, AfterViewInit, Component, Input, NgZone, OnDestroy, OnInit } from '@angular/core';
import {CommonModule} from '@angular/common';
import {Router} from '@angular/router';
import {Loader} from '@googlemaps/js-api-loader';
import {ImageService} from '../../services/image.service';
import {SceneService} from '../../services/scene.service';
import {environment} from "../../../environments/environment";

@Component({
  selector: 'app-image-map',
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [CommonModule],
  templateUrl: './image-map.component.html',
  styleUrls: ['./image-map.component.css']
})
export class ImageMapComponent implements OnInit, AfterViewInit, OnDestroy {
  @Input() sceneId!: string;
  @Input() imageHash!: string;

  private map!: google.maps.Map;
  private marker?: google.maps.Marker;

  protected isLoading = true;
  protected error: string | null = null;

  constructor(
    private imageService: ImageService,
    private sceneService: SceneService,
    private router: Router,
    private ngZone: NgZone,
  ) {
  }

  ngOnInit(): void {
  }

  ngAfterViewInit(): void {
    this.initMap();
  }

  ngOnDestroy(): void {
    this.clearMarker();
  }

  private async initMap(): Promise<void> {
    const loader = new Loader({
      apiKey: environment.maps.apiKey,
      version: 'beta',
      libraries: ['places', 'marker']
    });

    try {
      const [{Map}] = await Promise.all([
        loader.importLibrary('maps') as Promise<google.maps.MapsLibrary>,
        loader.importLibrary('marker') as Promise<google.maps.MarkerLibrary>
      ]);

      this.map = new Map(
        document.getElementById('image-map') as HTMLElement,
        {
          center: environment.maps.defaultCenter,
          zoom: environment.maps.defaultZoom,
          maxZoom: environment.maps.maxZoom,
          mapTypeControl: true,
          streetViewControl: false,
          fullscreenControl: true,
          gestureHandling: 'greedy',
          mapId: environment.maps.mapId
        }
      );

      this.loadSceneAndPlaceMarker();
    } catch (error) {
      console.error('Failed to initialize map:', error);
      this.error = 'The map could not be loaded';
    } finally {
      this.isLoading = false;
    }
  }


  private async loadSceneAndPlaceMarker(): Promise<void> {
    try {
      const scene = await this.sceneService.loadScene(this.sceneId);
      const inScene = scene?.images?.includes(this.imageHash);
      if (!inScene) {
        this.error = 'Photo not found in the scene';
        return;
      }

      const coords = await this.imageService.getExifCoordinates(this.imageHash);
      if (!coords || coords.lat == null || coords.lon == null) {
        this.error = 'Photo has no coordinates';
        return;
      }

      this.placeSingleMarker({lat: coords.lat, lng: coords.lon}, this.imageHash);
    } catch (err) {
      console.error('Failed to load scene data or photo coordinates:', err);
      this.error = 'The scene data could not be loaded';
    }
  }

  private placeSingleMarker(position: google.maps.LatLngLiteral, hash: string): void {
    this.clearMarker();

    this.marker = new google.maps.Marker({
      position,
      map: this.map,
      title: 'Photo'
    });

    this.marker.addListener('click', () => {
      this.ngZone.run(() => {
        this.router.navigate(['/scene', this.sceneId, 'picture', hash]);
      });
    });

    this.map.setCenter(position);
    this.map.setZoom(18);
  }

  private clearMarker(): void {
    if (this.marker) {
      this.marker.setMap(null);
      this.marker = undefined;
    }
  }
}
