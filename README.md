# Collaborative Trusted Camera (CTC)

Nearby phones photograph a scene at the same moment, confirm each other's location via Bluetooth and sign their photos in
secure hardware. The result is published on IPFS and anchored on a blockchain, so that anyone can verify it in the browser.

CTC is the prototype of a master's thesis: an Android app, a server and a website.

## How it works

```mermaid
sequenceDiagram
    participant A as Phones of the group
    participant S as Server
    participant I as IPFS
    participant P as Polygon
    participant W as Website
    A->>S: Log in, attest the key in the secure hardware
    S-->>A: Certificate
    S->>A: Synchronize clocks (every second)
    A->>A: Exchange location proofs via Bluetooth
    A->>S: Submit proofs
    A->>S: Anyone presses the shutter
    S->>A: Shared target time, 3 s ahead
    A->>S: Signed photos (C2PA)
    S->>I: Store photos and scene
    S->>P: Store the hash of the scene
    W->>P: Read the hash
    W->>I: Load, verify and rate the scene
```

1. **Attest:** The app creates its key in the secure hardware of the phone. Android Key Attestation proves this to the server.
2. **Capture together:** The server knows the clock offset of every phone and gives all of them the same target time.
3. **Confirm the location:** Nearby phones measure how fast another phone answers over Bluetooth LE.
4. **Sign:** The app signs every photo as a Content Credential (C2PA). The server verifies it and adds a second manifest.
5. **Publish:** Photos and scene are stored on IPFS, their hash in a smart contract on Polygon.
6. **Verify:** App and website rate the scene from A to E. The website only needs the blockchain and IPFS, not the server.

The details are described in [docs/architecture.md](docs/architecture.md).

## Privacy

**A published scene can not be taken back.** Every photo contains its exact location and time, the ID of the phone, and the IDs
and locations of its witnesses. Everybody can read and copy what is on IPFS and on the blockchain. Only photograph what may stay
public, and ask other people first.

## Status

This is a research prototype, not a product.

- Android 10 or newer, with Key Attestation and a locked bootloader.
- Accounts are created by the operator, there is no registration.
- Publishing a scene costs the operator about 0.04 POL.
- The round-trip limit bounds the delay, not the distance. It does not protect against a fast relay or against phones that lie
  together.
- With some combinations of phones, Android can leave a Bluetooth connection hanging. In one case a phone only accepted new
  connections after its Bluetooth service had been restarted. The cause is unknown.

## Repository

| Path | Content |
|---|---|
| `app` | Android app: login, groups, location proofs, gallery |
| `camera` | Camera of the app |
| `api` | Server (Spring Boot): coordination, verification, IPFS, blockchain |
| `c2pa` | Binding to the C2PA library `c2pa-rs` |
| `shared` | Shared code: packets, cryptography, attestation, rating, smart contract |
| `web` | Website (Angular) |
| `openapi.yaml` | API between app and server |
| `builder/`, `build.sh` | Build environment in Docker |
| `config/`, `keycloak/`, `docker-compose.yml` | Deployment: server, website, Keycloak, MySQL, IPFS node |
| `measurement/` | Measurements of location proofs and synchronization: raw data |
| `docs/` | Architecture and test plan |

## Run the tests

Only Docker is required. No phone, keys or accounts are needed.

```bash
cp .env.example .env
./build.sh test
```

The first run downloads the Android SDK and all libraries. `./build.sh` lists all other commands.

What only real phones can show is listed in [docs/test-plan.md](docs/test-plan.md).

## Run your own instance

You need a Linux machine with Docker, a domain with TLS, an RPC endpoint for Polygon and a wallet with some POL.

1. **Settings:** Fill in `.env`.
2. **Domain:** Replace `ctc.example.org` in all files that `git grep -l ctc.example.org` lists.
3. **Smart contract:** Deploy `shared/src/main/resources/contract/SceneRegistry.sol` with your wallet. Enter its address in
   `BlockchainUtils.kt` and `environment.ts`, there also its first block and your Google Maps map ID.
4. **Keys:** `./build.sh keys` creates them in `keys/` and enters the certificates in the sources. Keep `keys/app.p12`: Android only
   installs updates that are signed with the same key.
5. **Users:** Copy `keycloak/cc-users-0.json` to `keys/` and give every user a password:
   `"credentials": [{"type": "password", "value": "...", "temporary": false}]`. Other users also need a row with the same ID in
   the table `user`.
6. **Build and start:**

   ```bash
   ./build.sh server
   ./build.sh viewer
   ./build.sh apk
   mkdir -p ipfs mysql crash-reports
   docker network create ctc-net
   docker compose up -d
   ```

7. **Reverse proxy:** Put one with TLS in front and connect it to `ctc-net`, see `config/reverse-proxy.example.conf`.

## Measurement

In a test with five phones, **91.2 % of 1,000 location proofs** stayed within 35 ms at the first attempt and 98.1 % after one repeat. A
proof took 1.9 s on average. Setup and raw data, also with 8 to 64 rounds, are in [measurement/](measurement/README.md).

## License

[MIT](LICENSE)
