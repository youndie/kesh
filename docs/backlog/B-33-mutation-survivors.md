---
id: B-33
title: "What the first kaputt run left alive in resp, store and snapshot"
status: open
priority: P3
size: M
stage: stage-6-capacity
---

# B-33 — What no unit test pins: the first kaputt run

Mutation testing reaches kesh through sborka's `sborka.mutation` convention: kaputt, with its version pinned by sborka (youndie/kaputt#5). `resp`, `store`, `snapshot` and `server` apply it.

## How it was run

The last four `fix:` commits are all in `server`, which builds only for `linuxX64`. Its tests cannot run on the Mac the rollout runs on, so there was nothing to replay. The first run instead mutates the three JVM modules from the first commit (`2038141`). `server` runs only on Linux.

```bash
LOCAL=1 ./gradlew --no-configuration-cache :store:mutationTest \
  -Pmutation.since=$(git rev-list --max-parents=0 HEAD) -Pmutation.targets=jvm
```

The table below was taken with two time-bounded `store` tests excluded (`ActiveExpiryTest`, the random-eviction test of `EvictionTest`). They failed only while kaputt recorded coverage: the recorder slowed the guarded loops past their limits (youndie/kaputt#17). kaputt 0.1.0.21, through sborka 0.5.0.158, records a hit as one store and both pass in the coverage run, so the command above has no exclusion.

| module | mutants | killed | timed out | survived | never executed | time |
|---|---|---|---|---|---|---|
| `resp` | 423 | 306 | 2 | 115 | 15 | 311 s |
| `snapshot` | 269 | 180 | 12 | 77 | 11 | 143 s |
| `store` | 4504 | 2427 | 67 | 2010 | 704 | 999 s |

## Read this first

The `store` numbers say less than they seem to. Command semantics are held by the differential harness in `conformance`, which runs scripts against kesh and Redis 7.2 over TCP. That harness is a separate module and drives a running server, so kaputt cannot see it. Most `store` survivors sit in the command files (`StringCommands` 310, `RedisFloat` 253, `SortedSetCommands` 213, `Keyspace` 133, `KeyCommands` 117) and say "no unit test", not "nothing checks it".

The rows below are the holes that no suite covers.

## Holes

1. **The snapshot checksum is never checked against a known value, nor caught failing** (`snapshot/Crc32.kt`, `Snapshot.kt:191`).
   - Every mutant in the CRC table survives, and so does `crc` returning 0. Writer and reader share the function, so a wrong CRC is still self-consistent.
   - The message `checksum mismatch` survives too. No test damages a byte that only the checksum would catch.
   - What is missing:
     - a known-answer test, such as CRC32 of `123456789` = `0xCBF43926`;
     - a flipped payload byte that loads as `SnapshotException`.
2. **The snapshot header's checks** (`Snapshot.kt:134–139`). The magic `KESHSNAP`, the version check and their messages all survive: a file with another magic or version is never fed to the reader.
3. **The snapshot reader's length and truncation edges** (`Snapshot.kt:233–348`).
   - The 28-bit length guard (`> 28`), the truncation check (`< 0`) and the bounds near `:297`–`:312` survive moves by one.
   - What is missing: files cut at each field and lengths at the boundary.
4. **`RequestLimits`' defaults** (`resp/CommandReader.kt:14–15`). The 512 MiB bulk and 64 KiB inline limits can be moved by one. They are the protection against an oversized request, and no test sits at their edge.
5. **Inline argument parsing at its edges** (`resp/InlineArguments.kt:34–114`). Escapes survive: the `\x` hex ranges, both digit ranges in `hexValue`, `isSpace`'s `9..13`, and the quote ends. Redis's inline parsing is reached by `redis-cli` and telnet clients, and conformance covers only part of it.
6. **`ReplyWriter.clear()` is never exercised** (`resp/ReplyWriter.kt:61`). Removing `size = 0` survives. A connection keeps one writer across replies, so without the reset every reply would carry the ones before it.
7. **`RedisNumbers`' parsing edges** (`resp/RedisNumbers.kt:15–30`). The 21-digit limit and the sign and digit bounds survive. A string at exactly the digit limit, and at `Long.MIN_VALUE`, is not tried.

## Not holes

- **`ReplyWriter`'s growth comparisons** (`:68`, `:81`, `:83`). `ensure(2)` for `ensure(1)`, and `<` and `<=` swapped, only make the buffer grow earlier or larger.
- **Initial buffer capacities**: `CommandReader`'s 16 KiB (`:38`), `ReplyWriter`'s 4096 and 64 (`:9`, `:93`), `InlineArguments`' `ByteBuilder` 16 (`:118`). A buffer that grows on demand behaves the same from any start.
- **Message text** in `Reply.kt:59`, `Snapshot.kt` and `store` errors. A reply's error text is compared byte for byte by conformance, against a server kaputt cannot see.
- **`store` survivors in command code**, per the note above. A later pass should run conformance against a mutant build before treating any of them as a hole.
