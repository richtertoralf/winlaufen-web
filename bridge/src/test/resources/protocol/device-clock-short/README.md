# Short clock telegrams from a timing device, reference stream

Original WinLaufen Sprecher-PC TCP/4444 stream from a reference environment
with the original WinLaufen software and an emulated timing device. It is
evidence of WinLaufen 21.0 output, not of a field event. It contains no names
and no result data.

Why it matters (#115): with **Optionen → Setup → Abwicklung** set to
"Uhrzeit vom Zeitmessgerät einblenden" and a timing device that sends
time-of-day lines, WinLaufen sends one clock telegram per device line, but
only `Uhr` followed by the **first 7 characters** of the device line, for
example `Uhr14:46:0` (10 characters instead of the usual 11, `Uhr14:46:05`).
Which characters a real device sends at the start of its line is not known
(field test). A device that is silent or only sends timing impulses produces
no clock telegram.

Scenario (02.12.2026):
- WinLaufen 21.0, Sprecher-PC connected, clock source "timing device"
- emulated ALGE Timy (time-of-day mode) on a serial port, time-of-day lines
  in the format `HH:MM:SS.z`, about one per second

Stream, one TCP connection, server to client, unchanged from the first byte
(`aced0005`):

| File | Connection (UTC) | Bytes | SHA256 |
|---|---|---|---|
| `connection-1.bin` | 13:45:52–13:46:59 | 173 | `97d73bc5f7236deb5f7695c85028b902b8d6b6f3fd66854ea0263323ae1f38c8` |

Content: the stream header and 13 `String` objects, `Uhr14:46:0` seven
times (13:46:01.7–13:46:09.9 UTC) and `Uhr14:46:1` six times
(13:46:10.9–13:46:15.9 UTC), about 1 s apart, the first two 3 s apart. No
object follows for 43 s: the device was silent or only sent impulses, and
after switching the clock source to PC time (13:46:41) with the device still
configured, no clock telegram came either;
the connection ends with EOF at 13:46:59.

Do not modify or replace these fixtures merely to make tests pass.
