# Pursuit, reference stream

Original WinLaufen Sprecher-PC TCP/4444 stream from the reference environment
winlaufen-automation (original WinLaufen software, test installation with
generated input). It is evidence of WinLaufen 20 output, not of a field event.
All names are invented for the test.

Scenario (29.11.2026):
- WinLaufen 20.0, cross-country, class "Herren 21", 10 runners, one timing
  per runner
- WinLaufen 20 has no competition type of its own for a pursuit: race 1 is an
  interval start, race 2 is "Kombination 2. Rennen" of a series with a
  pursuit start (Jagdstart) at 11:00:00, bibs in the ranking of race 1
- the recording client connected before race 2; its finishes were entered in
  time order, each confirmed with ENTER; bib 8 entered as `8n` (did not start)

Stream:
- file: `server-stream.bin`, one TCP connection, server to client,
  unchanged from the first byte (`aced0005`)
- size: 5419 bytes
- SHA256: `ed92b2be088cbe848ed6462bd384d7e028a39883c45c4f99dbaad5b4f3b221f8`

Do not modify or replace this fixture merely to make tests pass.
