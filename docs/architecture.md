# Architecture

How the parts work together and why they are built this way.

## Scene

- **Trigger:** The server sets the capture 3 s ahead and sends it to all connected phones whose clock it knows. A group has only one
  countdown at a time.
- **Upload:** Accepted only from phones that received the trigger, up to 60 s after the capture, one photo per phone. Repeating the
  same upload is allowed, because the first answer may have been lost.
- **Publication:** 10 s after this period. If IPFS or the blockchain fails, the server tries up to 8 times within about an hour.
- **Website:** It only reads from the blockchain (`/rpc/`) and IPFS (`/ipfs/`) and works without the server.

## Rating

The same in the app (`ImageWitnessScoreStrategy.kt`) and on the website (`score.service.ts`).

- **Photo:** `sqrt(sync · witness)`
  - `sync`: 1 up to a deviation of 250 ms, 0.5 up to 500 ms, otherwise 0. The deviation is the upper bound `|Δt| + RTT/2`, because
    `Δt` alone hides the error of the clock offset.
  - `witness`: 1 with two or more witnesses, 0.5 with one, otherwise 0.
- **Scene:** `100 · tanh(0.2 · sum of the photos)`. A from 80, B from 60, C from 40, D from 20, otherwise E.

| Phones, all in sync and confirmed by each other | Result |
|---|---|
| 2 | 28 %, D |
| 3 | 54 %, C |
| 4 | 66 %, B |
| 6 | 83 %, A |

## Time

- **Synchronization every second, the best sample counts.** Its error is at most `RTT / 2 + age · 50 ppm`.
- **One clock** (`CaptureClock`): The app reads the wall clock once and then follows the monotonic clock. Changing the time of the phone
  has no effect until the app restarts, and then the server drops all older samples.
- **Frame of the camera stream** (`FramePicker`): During the countdown the camera delivers 30 frames per second. The app takes the one
  whose exposure starts closest to the target time. The stream only runs during the countdown, some camera drivers crash otherwise.
- **Capture time** is the start of the exposure reported by the sensor. Without a usable sensor time the arrival of the frame counts, and
  the photo says `source: saved`.
- **One sample for trigger and rating:** The server stores the offset and the delay it triggers with (`capture_context`) and writes the same
  values into the photo (`offset_ms`, `delay_ms`). The error of the offset is at most half the delay, so `|Δt| + RTT/2` is never below the
  real deviation. Later samples do not change a photo.

## Location proof

Distance bounding with the P-TREAD exchange of PASPORT (Nosouhi et al., IEEE TCSS 7(2), 2020). The prover wants to confirm its
location, the witness measures how fast it answers.

```mermaid
sequenceDiagram
    participant P as Prover
    participant W as Witness
    participant S as Server
    P-->>W: Advertisement: wants a proof
    opt WITNESS_SELECTION=server
        S->>W: Witness this prover
    end
    W->>P: Connect, fetch the request
    P->>W: Request with a and b, signed, encrypted for the server
    W->>P: Random value h
    loop 16 rounds
        W->>P: Challenge bit c
        P->>W: c = 0: bit of a, c = 1: bit of b xor h
    end
    W->>P: Result, signed, encrypted for the server
    P->>S: Submit the proof
```

- **The server requires** (`LocationProofService`): both signatures, all 16 answers correct, a median round-trip time of at most 35 ms,
  reported locations at most 200 m apart, a request not older than 5 minutes, and a witness that is not the prover.
- **The order matters:** The witness sends h only after it has the request. A prover that knew h could choose a = b xor h and answer before
  the challenge arrives.
- **Every witness gets its own a and b**, and every round is answered only once. Whoever knows both bits of a round can imitate the prover.
- **Median instead of mean:** Single missed connection intervals do not count, a relay slows down every round.
- **16 rounds** are a compromise. Almost half of them may be slow. An attacker could relay these and would have to guess the rest:
  (3/4)^9, about 7.5 %.
- **Only on a fast connection:** The witness waits for an interval of at most 15 ms without peripheral latency. If the other phone allows
  a latency, the prover asks for a connection without one (`BleAdvertiser`).
- **One repeat** for a proof that was too slow. Every attempt gives an attacker another chance to guess.
- **Who witnesses whom** is a strategy (`WitnessSelection` in the app and on the server), set with `WITNESS_SELECTION`. The server tells
  every phone when it connects:
  - `random` (default): Every witness picks a visible prover at random, provers that failed before come last. The server does not
    choose and accepts every witness. This does not protect against a prover that brings its own witnesses.
  - `server` (`WitnessCoordinator`): The server draws up to 5 random phones nearby and sends them one after another. The selection is
    kept for 5 minutes, otherwise an attacker could ask until its own phones are selected. With `ONLY_SELECTED_WITNESSES=true` the
    proofs of all other phones are rejected, only then it protects against such a prover.
- **Both roles at once** (`ExchangeLock`): A phone can witness and be witnessed at the same time, with one exchange per role.
- **Unused connections** (`IdleLinks`): A connection that the witness gave up can still succeed later. The app releases it after 6 s, only
  for addresses that belong to CTC.

## Content Credentials

- **Always two manifests:** The app signs the capture (`org.ctc.app`). The server adds an update manifest
  (`org.ctc.api`) with synchronization, witnesses and the state of the phone. Changing the image or the data breaks the signatures.
- **“Verified”** means a trusted signature and exactly two manifests.
- **Verified before signing:** A server manifest on a changed photo would make it look trustworthy. `C2paService.addManifest` therefore
  verifies the photo right before and after.
- **Photos from before December 2026** can only be read by `c2pa` 0.30.9, which the website keeps for them.

## Trusted phones

- The key is created in the StrongBox or the TEE and can not be exported.
- `KeyAttestationVerifier` requires a root certificate of Google, a fresh challenge, a key in secure hardware, a locked bootloader, a
  verified boot, the original app (package and signature) and no entry in Google's revocation list.

## Login

- Keycloak with PKCE and `state`: any app can register for `cc://keycloakresponse`, without the verifier an intercepted code is useless.
- The app renews its access token when a request needs it. It only logs out if Keycloak declares the login as ended, never because of an
  interruption.
- `cc-realm.json` is only imported at the first start. Later changes need `kcadm.sh` in the container `ctc-keycloak`.
