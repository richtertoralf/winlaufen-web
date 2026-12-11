# Class list and competition type change within one competition, reference stream (#254)

Original Sprecher-PC TCP/4444 stream from a reference environment with the
original WinLaufen software (test installation with generated input). It is
evidence of WinLaufen 21.0 output, not of a field event. All names are invented
for the test.

Scenario (11.12.2026, 18:45–18:51 CET): WinLaufen 21.0, Einzelstart,
evaluation by age class, classes Herren 21, Damen 21, Herren 31, Damen 31. One
connection throughout; no other competition was opened. None of the changes
sends a block of its own; each arrives with the next confirmed time:

| Block | Change in WinLaufen before it | Competition type and class list |
|---|---|---|
| 1–3 | – | `Standardwettkampf`, the four classes |
| 4–5 | late entry into the empty class Herren 36 | `Herren 36` added at index 4 |
| 6 | the late entry moved to Herren 21, Herren 36 empty again | four classes again |
| 7 | class renamed: Damen 31 → Damen 31 Elite | `Damen 31 Elite` at index 3 |
| 8 | competition type changed in the settings to DSV-Sprint | `DSV-Sprint`, class list unchanged |

Stream:
- file: `server-stream.bin`, one TCP connection, server to client,
  unchanged from the first byte (`aced0005`)
- size: 7054 bytes
- SHA256: `c66c47218e7871be14ab882e57869de1cd2d03d98fcb3abcb83cae2923cfe3ed`

Do not modify or replace this fixture merely to make tests pass.
