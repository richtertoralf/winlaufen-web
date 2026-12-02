# Short clock telegram directly before result blocks, reference stream

Original WinLaufen Sprecher-PC TCP/4444 stream from a reference environment
with the original WinLaufen software and an emulated timing device
(test installation with generated input). It is evidence of WinLaufen 21.0
output, not of a field event. All names are invented for the test.

Why it matters (#115): with the clock source "Uhrzeit vom Zeitmessgerät
einblenden" and a timing device that sends time-of-day lines, WinLaufen sends
clock telegrams in a short form, `Uhr` plus the first 7 characters of the
device line (for example `Uhr15:41:1`, 10 characters; see `device-clock-short`).
In this stream every result block follows such a short clock telegram within
18–49 ms. A reader must not take the short clock for the start of a result
block, and it must process the following block completely.

Scenario (02.12.2026):
- WinLaufen 21.0, biathlon, "Standardwettkampf", one class "Männer", round
  field 0; the class already holds results from earlier tests
- emulated ALGE Timy (time-of-day mode) on a serial port, time-of-day lines
  `HH:MM:SS.z` in local time, about one per second
- phase K1 (14:40:54–14:41:14 UTC): clock lines only
- phase K2: five times typed by hand and confirmed with Enter while clock
  lines continue, bibs 12–16; three of them timed to follow a clock line
  closely, two without timing (bibs 13 and 16)
- phase K3 (14:41:38–14:41:53 UTC): device silent, no object at all
- then WinLaufen closed the connection ("Trennen")

Stream, one TCP connection, server to client, unchanged from the first byte
(`aced0005`); times below are taken from the recorder:

| File | Connection (UTC) | Bytes | SHA256 |
|---|---|---|---|
| `connection-1.bin` | 14:40:51–14:41:59 | 6809 | `77000b0f626fd1b948a442c51ed503957d5f9133049a8b6ca68986014ba1340c` |

Content: the stream header, 43 short clock telegrams (14:40:54.8–14:41:37.9)
and 5 complete result blocks, each ending with `ende`, no `TC_BLOCKDATA`:

| Block | Last clock before it | Block starts | Bib of the timing |
|---|---|---|---|
| 1 | 14:41:14.891 | 14:41:14.940 | 12 |
| 2 | 14:41:18.901 | 14:41:18.936 | 13 |
| 3 | 14:41:23.914 | 14:41:23.946 | 14 |
| 4 | 14:41:28.928 | 14:41:28.946 | 15 |
| 5 | 14:41:32.938 | 14:41:32.957 | 16 |

The generator sent 44 clock lines; 43 clock telegrams arrived.

`inputs.jsonl` is the input log of the generator, one JSON object per line
(UTF-8, LF): `uhrquelle` (clock source setting), `seriell` and `sprecher_pc`
(connect/disconnect), `phase`, `uhrzeile` (device line in `zeile`, sent at
`gesendet_utc`), `zeit` (bib, round 1-based, typed time, `enter_utc`, distance
to the previous clock line) and `wall_utc` for each entry. SHA256 of `inputs.jsonl`:
`79f6e64de97dee2039993e8c27d48fa280444b59b8cdb3760ed24ee751040043`.

Do not modify or replace these fixtures merely to make tests pass.
