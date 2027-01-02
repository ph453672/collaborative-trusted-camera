import { ChangeDetectionStrategy, AfterViewInit, Component, Input, NgZone, OnDestroy, OnInit } from '@angular/core';
import {ImageService} from "../../services/image.service";
import {SceneService} from "../../services/scene.service";
import {Loader} from '@googlemaps/js-api-loader';
import {CommonModule} from "@angular/common";
import {Router} from "@angular/router";
import { MarkerClusterer, SuperClusterAlgorithm } from '@googlemaps/markerclusterer';
import {environment} from "../../../environments/environment";


@Component({
  selector: 'app-scene-map',
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [CommonModule],
  templateUrl: './scene-map.component.html',
  styleUrls: ['./scene-map.component.css']
})
export class SceneMapComponent implements OnInit, AfterViewInit, OnDestroy {
  @Input() sceneId!: string;

  private map!: google.maps.Map;
  private AdvancedMarkerElement!: typeof google.maps.marker.AdvancedMarkerElement;
  protected markers: google.maps.marker.AdvancedMarkerElement[] = [];
  private clusterer?: MarkerClusterer;
  private hashByMarker = new WeakMap<google.maps.marker.AdvancedMarkerElement, string>();

  private infoWindow!: google.maps.InfoWindow;
  protected isLoading = true;
  protected error: string | null = null;

  constructor(
    private imageService: ImageService,
    private sceneService: SceneService,
    private router: Router,
    private ngZone: NgZone
  ) {
  }

  ngOnInit(): void {
  }

  ngAfterViewInit(): void {
    this.initMap();
  }

  ngOnDestroy(): void {
    this.clearMarkers();
  }

  private async initMap(): Promise<void> {
    const loader = new Loader({
      apiKey: environment.maps.apiKey,
      version: 'beta',
      libraries: ['places', 'marker']
    });

    try {
      const [{Map}, {AdvancedMarkerElement}] = await Promise.all([
        loader.importLibrary('maps') as Promise<google.maps.MapsLibrary>,
        loader.importLibrary('marker') as Promise<google.maps.MarkerLibrary>
      ]);
      this.AdvancedMarkerElement = AdvancedMarkerElement;

      this.map = new Map(
        document.getElementById('scene-map') as HTMLElement,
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

      this.infoWindow = new google.maps.InfoWindow();
      await this.loadSceneData();

    } catch (error) {
      console.error('Failed to initialize map:', error);
      this.error = 'The map could not be loaded';
    } finally {
      this.isLoading = false;
    }
  }
  private async loadSceneData(): Promise<void> {
    try {
      const sceneData = await this.sceneService.loadScene(this.sceneId);
      if (sceneData?.images?.length) {
        await this.loadAndDisplayImages(sceneData.images);
      } else {
        this.error = 'No photos found in the scene';
      }
    } catch (error) {
      console.error('Failed to load scene data:', error);
      this.error = 'The scene data could not be loaded';
    }
  }

  private async loadAndDisplayImages(imageHashes: string[]): Promise<void> {
    try {
      const imagesWithCoords = (await Promise.all(
        imageHashes.map(async hash => {
          const coords = await this.imageService.getExifCoordinates(hash);
          return {hash, ...coords};
        })
      )).filter((img): img is { hash: string; lat: number; lon: number } =>
        img.lat !== undefined && img.lon !== undefined
      );

      if (!imagesWithCoords.length) {
        this.error = 'No photos with coordinates found';
        return;
      }

      const positions = this.addMarkers(imagesWithCoords);
      this.fitToPositions(positions);
    } catch (error) {
      console.error('Failed to load photos:', error);
      this.error = 'The photos could not be loaded';
    }
  }

  private addMarkers(images: { hash: string; lat: number; lon: number }[]): google.maps.LatLngLiteral[] {
    this.clearMarkers();

    const positions: google.maps.LatLngLiteral[] = [];
    const newMarkers: google.maps.marker.AdvancedMarkerElement[] = [];

    images.forEach(img => {
      const pos: google.maps.LatLngLiteral = {lat: img.lat, lng: img.lon};
      positions.push(pos);

      const container = document.createElement('div');
      Object.assign(container.style, {
        width: '60px',
        height: '60px',
        overflow: 'hidden',
        borderRadius: '8px',
        border: '2px solid #fff',
        boxShadow: '0 2px 8px rgba(0,0,0,.25)',
        background: '#fff'
      });

      const imgEl = document.createElement('img');
      imgEl.src = this.imageService.getIpfsUrl(img.hash);
      imgEl.alt = 'Photo';
      Object.assign(imgEl.style, {
        width: '60px',
        height: '60px',
        maxWidth: '60px',
        maxHeight: '60px',
        objectFit: 'cover',
        display: 'block'
      });

      container.appendChild(imgEl);

      const marker = new this.AdvancedMarkerElement({
        position: pos,
        content: container,
        gmpClickable: true,
        collisionBehavior: google.maps.CollisionBehavior.REQUIRED
      });

      this.hashByMarker.set(marker, img.hash);

      marker.addListener('click', () => {
        this.ngZone.run(() => {
          this.router.navigate(['/scene', this.sceneId, 'picture', img.hash]);
        });
      });
      newMarkers.push(marker);
    });

    this.clusterer?.clearMarkers();
    this.clusterer = new MarkerClusterer({
      map: this.map,
      markers: newMarkers,
      algorithm: new SuperClusterAlgorithm({
        radius: 80,
        minPoints: 2,
        maxZoom: 22
      }),
      renderer: {
        render: ({ count, position }) => {
          const el = document.createElement('div');
          el.style.cssText = `
            width:60px;height:60px;
            display:grid;place-items:center;
            background:rgba(0,0,0,.75);color:#fff;font-weight:700;
            border:2px solid #fff; box-shadow:0 4px 12px rgba(0,0,0,.35);
            border-radius:8px;
            user-select:none;
          `;
          el.textContent = String(count);
          return new this.AdvancedMarkerElement({
            position,
            content: el,
            gmpClickable: true
          });
        }
      },

      onClusterClick: (event, cluster) => {
        const at = event.latLng ?? cluster.position;
        const clusterMarkers = cluster.markers as google.maps.marker.AdvancedMarkerElement[];
        this.openClusterChooser(at, clusterMarkers);
      }
    });

    this.markers = newMarkers;
    return positions;
  }

  private fitToPositions(positions: google.maps.LatLngLiteral[]): void {
    if (!positions.length) return;

    const doFit = () => {
      if (positions.length === 1) {
        this.map.setCenter(positions[0]);
        this.map.setZoom(30);
      } else {
        const bounds = new google.maps.LatLngBounds();
        positions.forEach(p => bounds.extend(p));
        this.map.fitBounds(bounds, {top: 80, right: 80, bottom: 80, left: 80});
        const z = this.map.getZoom() ?? 0;
        if (z > 30) this.map.setZoom(30);
      }
    };

    if (this.map.getBounds()) {
      doFit();
    } else {
      const onceIdle = this.map.addListener('idle', () => {
        onceIdle.remove();
        doFit();
      });
    }
  }

  private openClusterChooser(
    anchor: google.maps.LatLng | google.maps.LatLngLiteral,
    clusterMarkers: google.maps.marker.AdvancedMarkerElement[]
  ) {
    const wrap = document.createElement('div');
    wrap.style.cssText = 'max-width:280px;max-height:320px;overflow:auto;padding:8px';

    const grid = document.createElement('div');
    grid.style.cssText = 'display:grid;grid-template-columns:repeat(2,1fr);gap:8px';

    clusterMarkers.forEach(m => {
      const hash = this.hashByMarker.get(m);
      if (!hash) return;

      const img = document.createElement('img');
      img.src = this.imageService.getIpfsUrl(hash);
      img.alt = 'Photo';
      img.style.cssText = `
        width:70px;height:70px;object-fit:cover;border-radius:8px;
        box-shadow:0 1px 6px rgba(0,0,0,.25);cursor:pointer
      `;
      img.addEventListener('click', () => {
        this.infoWindow.close();
        this.ngZone.run(() => {
          this.router.navigate(['/scene', this.sceneId, 'picture', hash]);
        });
      });

      grid.appendChild(img);
    });

    wrap.appendChild(grid);

    this.infoWindow.setContent(wrap);
    this.infoWindow.setOptions({ position: anchor });
    this.infoWindow.open({ map: this.map });
  }

  private clearMarkers(): void {
    this.clusterer?.clearMarkers();
    this.clusterer = undefined;
    this.markers = [];
    this.infoWindow?.close();
  }
}
