# Evaluation modes, reference stream

Original WinLaufen Sprecher-PC TCP/4444 stream from the reference environment
winlaufen-automation (original WinLaufen software, test installation with
generated input). It is evidence of WinLaufen 20 output, not of a field event.
All names are invented for the test.

Scenario (28.11.2026):
- WinLaufen 20.0, cross-country, Standardwettkampf, one timing per runner,
  mass start
- 20 runners in 4 age classes (Herren 21, Damen 21, Herren 31, Damen 31) in
  2 categories (Männer, Frauen) on 2 courses
- 7 finishes evaluated by age class, then the evaluation switched while
  connected to categories, 7 finishes, then to "independent of class",
  6 finishes; each finish confirmed with ENTER

Stream:
- file: `server-stream.bin`, one TCP connection, server to client,
  unchanged from the first byte (`aced0005`)
- size: 19119 bytes
- SHA256: `9f7b85afa5a20879ed9dadd5656439f0c6eb9bdbfe88fdec87449aa6fc798068`

Do not modify or replace this fixture merely to make tests pass.
