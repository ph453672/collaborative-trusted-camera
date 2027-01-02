# Location proofs

Location proofs between five phones, measured on 1 and 2 January 2027. Every variant has 1,000 proofs from two runs of 500.

```bash
node evaluate.mjs
```

## Results

A proof is **valid** if the median of its round-trip times is at most 35 ms.

| File | Rounds | Variant | Valid at the first attempt | After one repeat | Mean duration |
|---|---|---|---|---|---|
| `16-rounds.csv` | 16 | default | **91.2 %** | 98.1 % | 1.87 s |
| `16-rounds-assigned.csv` | 16 | the server assigns the witnesses | 89.0 % | 95.7 % | 1.90 s |
| `16-rounds-one-role.csv` | 16 | a phone is witness or prover, not both at once | 91.0 % | 96.1 % | 1.87 s |
| `8-rounds.csv` | 8 | | 80.0 % | 94.3 % | 1.69 s |
| `32-rounds.csv` | 32 | | 89.6 % | 98.2 % | 2.52 s |
| `64-rounds.csv` | 64 | | 91.7 % | 98.8 % | 3.74 s |

## Setup

| Phone | System |
|---|---|
| Pixel 10 | Android 17 |
| OnePlus 11 | Android 16 |
| Pixel 6 | Android 15 |
| OnePlus 6 | Android 15 |
| Redmi Note 11 | Android 13 |

- **Environment:** one room, up to 5 m apart, not moved, charging, screen on, same Wi-Fi.
- **Procedure:** Every phone requests one proof per minute, and every other phone witnesses it. By default, a witness chooses its provers
  itself and all phones are witness and prover at once. The first 500 first attempts of each run count.
- **App:** the same build for all runs. The number of rounds and the variant were set by switches for the measurement.

## Columns

| Column | Meaning |
|---|---|
| `run` | Run, 1 or 2 |
| `request` | Number of the request in its run |
| `attempt` | 1: first attempt, 2: repeat after a proof that was too slow |
| `witness`, `prover` | The phone that measured and the phone that was confirmed, the prover is empty if it was not recorded |
| `completed_s` | Completion in seconds since the start of the first counted proof of the run |
| `duration_ms` | Duration including the connection setup |
| `setup_ms` | Everything except the rounds |
| `median_rtt_ms` | Median of the round-trip times |
| `rtt_1_ms` and following | Round-trip time of each round, measured by the witness |
