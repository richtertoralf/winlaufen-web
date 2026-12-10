# Table of another class under a class index, reference streams (#222)

Original Sprecher-PC TCP/4444 streams from a reference environment with the
original WinLaufen software and the manufacturer's WinSpringen/NK demo (test
installation with generated input). They are evidence of the output of these
programs, not of a field event. All names are invented for the test.

Observed rule, in both programs: after `n` or `d` the program sends the table of
the class edited last under the class index of the person concerned. If that was
the same class, the block is right (unchanged); otherwise it carries the rows of
another class. The original Sprecher-PC 2022-1 shows such a block under the
addressed class, without any mark, and keeps it in its class view until the
next block for that class.

Recordings of 09.12.2026, each one TCP connection, server to client, unchanged
from the first byte (`aced0005`):

| File | Program and scenario | Blocks | Wrong blocks | SHA256 |
|---|---|---|---|---|
| `winlaufen-dsv-sprint-ff.bin` | original WinLaufen, DSV-Sprint mit FF, 4 classes; a correction in Herren 31, 6 s later `d` in Damen 31 | 34 | 18 (Damen 31 with the rows of Herren 31) | `f7b8059a9bbd33d8b0dd10f8618b5fe364849f3462bde22fc5f2b6c124a73ec6` |
| `winlaufen-n-and-d.bin` | WinLaufen 21.0, DSV-Sprint mit FF, same classes, original Sprecher-PC connected; `n` in Herren 21 after entries in Damen 31, later `d` in Damen 31 after a correction in Herren 31 | 16 | 9 (Herren 21 with Damen 31), 15 (Damen 31 with Herren 31) | `0cdd0d30f9cbbda617a4f59e9813c7f4ecb23a14340b5f29854f47a4f89fabc7` |
| `winspringen-n-and-d.bin` | WinSpringen/NK demo, jumping, S14 (bibs 1–3) and S15 (bibs 4–6), 2 rounds, original Sprecher-PC connected; `n` in round 2 of S15 after an S14 jump, later `d` for a round-2 jump in S15 | 11 | 8 and 11 (S15, round 2, with the S14 table) | `4b9362c65678bc0e2dc2826a8f5b5ecfe0348e6153781abb339bdb6d7da93997` |

The DSV-Sprint classes are Herren 21 (bibs 1–2), Damen 21 (3–4), Herren 31
(5–10) and Damen 31 (11–16).

Do not modify or replace these fixtures merely to make tests pass.
