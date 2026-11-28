# Multiple timings per runner, reference streams

Original WinLaufen Sprecher-PC TCP/4444 streams from the reference environment
winlaufen-automation (original WinLaufen software, test installation with
generated input). They are evidence of WinLaufen 20 output, not of a field
event. All names are invented for the test.

Scenario (28.11.2026):
- WinLaufen 20.0, cross-country, Standardwettkampf, evaluation by age class
- class "Herren 21": 3 timings per runner, 10 runners
- class "Damen 21": 2 timings per runner, 10 runners
- interval start every 30 s, both classes mixed, so rounds overlap in time
- timings entered in race-time order, each confirmed with ENTER
- special cases: a missing intermediate timing (added later), a runner giving
  up after round 1, a corrected time, a corrected bib, a deleted time

Streams, each one TCP connection, server to client, unchanged from the first
byte (`aced0005`):

| File | Connection (UTC) | Blocks | SHA256 |
|---|---|---|---|
| `connection-1.bin` | 22:00:39–22:03:04 | 28 | `87c93ce4634ad955b39bf9e07c99e7df31a5934c5ffb6f6ed0dc09a645fb679a` |
| `connection-2.bin` | 22:03:10–22:04:58 | 20 | `c670e5e912a90b9b0b700c0e6c244981a72615bb9b93a311566ef32bb1b1c88c` |
| `connection-3.bin` | 22:09, later additions | 2 | `d8ad5309f2e328b1c636a605f6986b80efdd608694d96abebb550ddc062b3762` |

Between connection 1 and 2 the recording client disconnected and reconnected
during the race.

Do not modify or replace these fixtures merely to make tests pass.
