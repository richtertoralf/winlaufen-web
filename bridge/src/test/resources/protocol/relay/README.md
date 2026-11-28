# Relay reference stream

Original WinLaufen Sprecher-PC TCP/4444 stream from the reference environment
winlaufen-automation (original WinLaufen software, test installation with
generated input). It is evidence of WinLaufen 20 output, not of a field event.
All names of runners, teams and associations are invented for the test.

Scenario (28.11.2026, 20:54–21:07 UTC):
- WinLaufen 20.0, sport type Biathlonstaffel, evaluation by age class
- one class "Männer", 20 teams × 4 runners, mass start
- 12 timings per team (per runner: prone, standing, exchange or finish)
- timings entered in race-time order, each confirmed with ENTER

Stream:
- file: `server-stream.bin`, one TCP connection, server to client,
  unchanged from the first byte (`aced0005`)
- size: 214647 bytes
- SHA256: `40cbb95a5ee31b0f7e19a8b97bd1c33eeb98505cc395fd6a9410ed44926838bc`

The first result block comes from a single check entry before the race and
repeats the content of the first race block; the race itself is blocks 2–241.

Do not modify or replace this fixture merely to make tests pass.
