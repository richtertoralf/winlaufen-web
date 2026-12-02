# Biathlon without clock telegrams, reference stream

Original WinLaufen Sprecher-PC TCP/4444 stream from a reference environment
with the original WinLaufen software (test installation with generated
input). It is evidence of WinLaufen 21.0 output, not of a field event. All
names are invented for the test.

Why it matters (#115): in WinLaufen 21.0, **Optionen → Setup → Abwicklung**
was set to "Uhrzeit vom Zeitmessgerät einblenden" and no timing device with a
clock was attached. WinLaufen then sends **no clock telegrams at all**, only
result blocks. The stream contains no `Uhr…` string and no other periodic
object. A comparison run with "PC-Zeit einblenden" on the same installation
sent one clock telegram per second again.

Scenario (02.12.2026):
- WinLaufen 21.0, biathlon, "Standardwettkampf", evaluation by age class
- one class "Männer", three timings configured per runner (packet field 4
  `roundsOrTeamSize` = 2), two used in the input (round field 0 and 1)
- times typed by hand (bib, round, time); shooting results from an emulated
  HoRa 2000 printer output (serial), one line per bout, before each timing
- 8 timings in round 0, then bib 11 typed by mistake and corrected to bib 9
  about 5 s later, then 4 timings in round 1
- after the last timing the connection stayed open for about 70 s without
  input, then WinLaufen closed it ("Trennen")

Stream, one TCP connection, server to client, unchanged from the first byte
(`aced0005`):

| File | Connection (UTC) | Bytes | SHA256 |
|---|---|---|---|
| `connection-1.bin` | 11:39:35–11:42:32 | 6212 | `8849bea11d305e27c77d5dac661753c91762c507f7d63164d25c75b8f216c0cb` |

The stream holds the stream header and 13 result blocks; the connection ends
with EOF at 11:42:32 UTC. There are gaps of more than 4 s between all blocks
and about 72 s after the last one.
Observed: bib 4 (round 0, Enter at 11:40:07.7) got no block of its own; the
next block (bib 5) contains both timings. The same bundling was seen on
29.11.2026 with HoRa input (see `biathlon-individual`). The correction
produced its own block.

`inputs.jsonl` is the input log of the generator, one JSON object per line
(UTF-8, LF): `sprecher_pc` (connect/disconnect with WinLaufen's message),
`schiessen` (bib, bout, misses; raw printer records removed), `zeit` (bib,
round 1-based, typed time in local time), `korrektur_stnr` (from, to) and
`wall_utc` for each input. SHA256 of `inputs.jsonl`:
`474aff4c8f6e330bdb3303cf185ccfdbc8be98cda7165c6d0e1a12cab56e3924`.

Do not modify or replace these fixtures merely to make tests pass.
