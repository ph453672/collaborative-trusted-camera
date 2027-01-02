# Synchronization: photos under different network delays

Five phones take photos together while the connection of each phone to the server is delayed artificially on the local Wi-Fi. No mobile
networks were involved. `network-delay.csv` compares how far each photo really was from the common capture time with the maximum deviation
that the system states for it.

| Run | Networks | Photos | Actual deviation above the stated maximum |
|---|---|---|---|
| 1 | fixed profiles | 129 | 3, by at most 0.3 ms |
| 2 | fixed profiles | 180 | 2, by at most 0.6 ms |
| 3 | random per phone, 0 to 1200 ms added in total | 237 | 0 |

Runs 1 and 2 used a server that cut values to whole milliseconds.

### Networks

Added delay in ms on top of the local Wi-Fi, medians over all photos of a network. `random` stands for 120 different settings: in each of 24
rounds every phone got its own total of 0 to 1200 ms, split at random between the two directions.

| Network | Phone to server | Server to phone | Photos | RTT (ms) | Actual deviation (ms) | Maximum deviation (ms) |
|---|---|---|---|---|---|---|
| `normal` | 0 | 0 | 33 | 8 | 7 | 11 |
| `slow` | 150 | 150 | 34 | 309 | 6 | 162 |
| `veryslow` | 600 | 600 | 34 | 1203 | 9 | 606 |
| `jitter` | 0 to 400 | 0 to 400 | 40 | 144 | 31 | 77 |
| `spikes` | 40, in 30 % of the messages 300 to 1000 | the same | 40 | 90 | 10 | 53 |
| `up300` | 300 | 0 | 34 | 308 | 149 | 162 |
| `down300` | 0 | 300 | 36 | 308 | 147 | 162 |
| `up700` | 700 | 0 | 38 | 708 | 349 | 362 |
| `up1100` | 1100 | 0 | 20 | 1108 | 546 | 563 |
| `random` | random | random | 237 | 629 | 96 | 327 |

| Column | Meaning |
|---|---|
| `run`, `scene`, `phone` | Run, number of the scene in its run, phone that took the photo |
| `network` | Delay profile, `random` in run 3 |
| `added_delay_up_ms`, `added_delay_down_ms` | Added delay from phone to server and back, a range if it varied |
| `rtt_ms` | Round-trip time stored in the photo |
| `actual_deviation_ms` | Real offset from the common capture time, measured against the clock of the server |
| `max_deviation_ms` | Maximum deviation according to the values stored in the photo |
| `clock_error_ms` | Uncertainty of the clock comparison behind `actual_deviation_ms` |
