# DSV-Sprint with several groups per heat, reference stream (#203)

Original Sprecher-PC TCP/4444 stream from a reference environment with the
original WinLaufen software (test installation with generated input). It is
evidence of WinLaufen 21.0 output, not of a field event. All names are invented
for the test.

Scenario (12.12.2026, 00:09–00:21 CET): WinLaufen 21.0, DSV-Sprint, prolog as
single start, final rounds in groups of six, two promoted and two relegated per
group. Herren 31 with 18 people (bibs 1–18) in three groups, Damen 31 with 4
(bibs 19–22) in one; heats 1–3. In the heats only the finishing order is
entered. One connection throughout.

| Blocks (0-based) | Input in WinLaufen |
|---|---|
| 0–21 | prolog, 22 finish times |
| 22–43 | heat 1 |
| 44–55 | heat 2, groups 1 and 2 of Herren 31 |
| 56–57 | correction of heat 1 while heat 2 runs: places 4 and 5 of group 1 swapped (bibs 10 and 16), two inputs |
| 58–67 | heat 2, group 3 of Herren 31 and Damen 31 |
| 68–89 | heat 3 |

What it shows:
- the round is 0 in every block;
- `H1`–`H3` hold "place/group" of each heat, `-/-` means no result;
- after the correction WinLaufen forms the groups of heat 2 again from the
  corrected heat 1: bib 10 ran heat 2 in group 1 and then shows `1/2`, bib 16
  ran it in group 2 and then shows `6/1`.

Stream:
- file: `server-stream.bin`, one TCP connection, server to client,
  unchanged from the first byte (`aced0005`)
- size: 131769 bytes
- SHA256: `2c5beab11a31ad2d1ab634f59dce5d56929019517a91488b8273853561c48c1a`

Do not modify or replace this fixture merely to make tests pass.
