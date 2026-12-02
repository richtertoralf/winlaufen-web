# Biathlon individual race, reference streams

Original WinLaufen Sprecher-PC TCP/4444 streams from a reference environment
with the original WinLaufen software (test installation with generated
input). They are evidence of WinLaufen 20 output, not of a field event. All
names are invented for the test.

Scenario (29.11.2026):
- WinLaufen 20.0, biathlon, "Standardwettkampf", evaluation by age class
  (packet header field 0 "Standardwettkampf", field 1 = 1)
- one class "Männer", 20 entries, 19 started
- interval start every 15 s from 23:38:00 local time (22:38 UTC), bibs 1–20
- shooting `ls` (two bouts, prone and standing), penalty loops, no time penalty
- 3 timings per runner: after the first bout, after the second bout, finish;
  round field 0, 1, 2
- times typed by hand in real time (time field, Shift+Tab, bib, Enter; no
  channel); shooting results from an emulated HoRa 2000 printer output
  (serial, "HoRa 2000, Schießfehler"), one line per bout
- special cases: bib 12 did not start (`12n` before the first start, appears
  in no table); bib 17 gave up (`17a`, about 60 s after its first timing; it
  keeps its round-0 time, and its shooting cell is empty from the next block);
  no corrections, no deletions

Streams, each one TCP connection, server to client, unchanged from the first
byte (`aced0005`):

| File | Connection (UTC) | Bytes | SHA256 |
|---|---|---|---|
| `connection-1.bin` | 22:28:08–22:42:11 | 14407 | `39cb921396f617458bfdd539284a68b6d8d39ea7794b292dca5a432c7678e26f` |
| `connection-2.bin` | 22:42:14–22:57:36 | 58313 | `00cbf5e8a1f5cf0e3759959a0ef72c74cfe3d28d38953246d9329c898cd5812a` |

Before 22:38 UTC both connections carry only clock telegrams.

Connection 1 ends with the complete block of 22:42:11.496 (bib 8, closing
`ende`), followed by `77 0E` (`TC_BLOCKDATA`, 14 bytes) at bytes 14391–14406,
whose content is the clock string `74 00 0B "Uhr23:42:11"`. Nothing is missing
after it. The recording client stopped reading there and
reconnected 3 s later; no input happened in that gap, so only clock telegrams
are missing. Observed afterwards: bibs 9 and 6 (round 0) arrived together in
one block at 22:42:21.7, and there was no separate block for bib 9. Assumed,
not verified: the missing block is related to the client that had just
disconnected. Without a disconnect, every time arrived in its own block in a
later probe, even at 0.5 s spacing.

`inputs.jsonl` is the input log of the generator, one JSON object per line:
`start_simulation` (plan; only the second one, start 23:38, is valid, the
first was cancelled before any input), `zeit` (typed time, bib, round),
`schiessen` (HoRa line in `hora`), `nicht_am_start`, `aufgabe`,
`hora_pruefung` (a check by the generator, no input in WinLaufen) and `ende`.
Its field `winlaufen_web` says "Testbuild 0.4.9"; WinLaufen Web 0.5.0 (build
`2523b14`) was actually running. SHA256 of `inputs.jsonl`:
`8f26885aa8edfb9430c2ca2115ddbaad0139721487e124114c73fa44c5475c99`.

Do not modify or replace these fixtures merely to make tests pass.
