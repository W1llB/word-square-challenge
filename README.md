# Word Square

A command-line solver for the word-square challenge. It tries rows in
lexicographic order and prints the first valid square it finds, not necessarily
the example from the brief.

## Build, run, and test

Use a **Java 17 JDK or newer** to build. The compiled program runs on Java 17 or newer.
No Maven or Gradle is needed. Run these commands from the project root.
If `enable1.txt` is missing, download the dictionary suggested by the brief:

```sh
curl -fL https://norvig.com/ngrams/enable1.txt -o enable1.txt
```

Build and solve the first challenge case:

```sh
mkdir -p out
javac --release 17 -encoding UTF-8 -d out src/*.java
java -cp out WordSquare 4 aaccdeeeemmnnnoo
```

Expected output:

```text
moan
once
acme
need
```

Run the full test suite:

```sh
javac --release 17 -encoding UTF-8 -cp out -d out test/*.java
java -cp out WordSquareTest enable1.txt
```

This runs the local tests, the introductory example, and all four challenge
cases. The dictionary-backed tests check shape, symmetry, dictionary membership,
and exact letter counts instead of requiring the example solutions. The local
tests compare the solver against an independent brute-force search for all 2,560
three-by-three puzzles over `a` and `b` (all 256 subsets of the eight possible
words, and all ten letter counts). Run `java -cp out WordSquareTest` to run just
the local tests without downloading a dictionary.

### Read a puzzle from a file

Save a UTF-8 text file with exactly two lines: the size on line 1 and the
letters on line 2. For example, save this as `puzzle.txt`:

```text
4
aaccdeeeemmnnnoo
```

```sh
java -cp out WordSquare puzzle.txt
```

The file form avoids putting a long letter string on the command line. It
doesn't change the cost of searching for a solution.

The dictionary defaults to `enable1.txt` in the current directory. To use a
different local UTF-8 word list (one word per line), use either form:

```sh
java -cp out WordSquare 4 aaccdeeeemmnnnoo my-dictionary.txt
java -cp out WordSquare --file puzzle.txt my-dictionary.txt
```

Both input forms are case-insensitive and require exactly size² ASCII letters.
Output is lowercase. Repeated words are allowed.

Success prints only the square to stdout (exit 0). No solution prints a message
to stderr (exit 1). Invalid input, an unreadable input or dictionary file, or
failure to write the square reports an error on stderr (exit 2).

## How it works

- **Prepare:** Sort dictionary words of the right length and discard any word
  that cannot fit the puzzle's letter supply.
- **Find candidates:** Read down the next column to get the next row's required
  prefix. Two binary searches find its matching words in the sorted dictionary.
- **Reject dead ends:** Budget one letter for a new diagonal cell and two for
  each cell to its right: one for the cell itself and one for its forced mirror.
  The row's prefix was already reserved by earlier rows. Reject the branch if
  the letters run out or any later row's prefix has no dictionary match.
  Every odd letter count also needs a remaining diagonal cell because all
  off-diagonal cells come in matching pairs.
- **Descend or backtrack:** Commit the new reservations when taking a branch;
  release those same reservations when undoing it. An explicit stack tracks
  where to resume without relying on JVM recursion depth.
- **Finish:** The prefixes enforce symmetry. Filling all `n²` cells without
  exceeding any letter count uses exactly the supplied letters. If the search
  exhausts every branch, there is no solution for that dictionary.

## Performance benchmarks

From the project root, compile both the solver and the benchmark before comparing runs:

```sh
mkdir -p out
javac --release 17 -encoding UTF-8 -d out src/*.java test/*.java
java -Xmx1g -cp out WordSquareBenchmark enable1.txt
```

The fixtures in [`test/fixtures/performance`](test/fixtures/performance) use the
full ENABLE word list, not a dictionary limited to the solution words:

| Fixture | Expected result |
|---|---|
| `5-feast.square` | A 5 × 5 square from the challenge brief |
| `6-public.square` | A 6 × 6 square found in ENABLE |
| `7-bravado.square` | A 7 × 7 square from the challenge brief |
| `7-near-miss.puzzle` | No solution in ENABLE after replacing one `e` in the 7 × 7 puzzle with `i` |

Each `.square` file supplies a known solution. The runner checks it against the
dictionary, sorts its letters into a puzzle, and accepts any valid answer. It
reports the one-time dictionary read separately from median index-building and
search times (seven measured runs after three warmups per fixture). Every
result is checked outside the timed sections. There are no timing-based pass
thresholds; compare results using the same dictionary, JVM, heap, and machine.

After the timing runs, the runner prints **Untimed search diagnostics** for each fixture:

- **Indexed words that fit the puzzle's supply:** how many dictionary words
  remain after filtering by the puzzle's letters.
- **Row words tried:** every word the solver tries as a row, including repeated
  tries in different partial squares.
- **Rows kept for further search:** rows the solver keeps while it tries to fill
  the next row. This excludes the final row of a completed square.
- **Rows rejected:** counts for each reason a row is skipped:
  - **Not enough letters:** the row and its matching cells don't fit the letters left.
  - **Too many odd letter counts:** more odd counts remain than diagonal cells.
    The runner also flags puzzles that fail this check before trying any row words.
  - **No word for the next row** or **no word for a later row:** the required
    prefix has no match in the filtered dictionary.
- **Prefixes checked for later rows:** how often the solver looks beyond the
  next row. Compare this with **No word for a later row** to see how often
  those checks rule out a partial square, not how long each check takes.

The search measurement includes filtering the index for the puzzle's letter
supply. The near miss has to exhaust the remaining branches rather than
stop at the first solution; puzzle size alone does not predict runtime.

### Effect of search optimizations

The timing comparisons were run separately on the same machine (Java 21,
1 GiB heap). Each optimization has its own baseline.

| Optimization | Fixture | Metric | Before | After |
|---|---|---|---:|---:|
| Filter by letter counts and check later row prefixes | `7-near-miss` | Median search time | 8.51 s | 1.81 s |
| Filter by letter counts and check later row prefixes | `7-bravado` | Median search time | 533 ms | 121 ms |
| Reserve letters for mirrored cells | `7-near-miss` | Median search time | 3.14 s | 119 ms |
| Reserve letters for mirrored cells | `7-bravado` | Median search time | 121 ms | 36 ms |
| Reject rows with too many odd letter counts | `7-near-miss` | Row words tried | 393,796 | 348,222 |
| Reject rows with too many odd letter counts | `6-public` | Row words tried | 109,864 | 35,048 |

The speedups are specific to these fixtures. Row counts show how much search
work was avoided without relying on timing measurements.

## Stress-testing and practical limits

Two synthetic dictionaries complement the real-word benchmarks by isolating
specific limits. For the deep case, use a
single word of 4,500 `a`s and a matching all-`a` puzzle. For the branching cases,
use the eleven 11-letter words with one `b` at each possible position and `a`
everywhere else. A square must use exactly eleven `b`s, but the solver does not
know that up front and has to backtrack for the unsatisfiable input.

| Puzzle | Input letters | Result | Elapsed | Peak RSS |
|---|---|---|---:|---:|
| 4,500 × 4,500, single candidate | 20,250,000 `a`s | Solved | 2.04 s | 141 MiB |
| 11 × 11, multiple solutions | 110 `a`s, 11 `b`s | Solved | 0.41 s | 42 MiB |
| 11 × 11, late failure | 109 `a`s, 12 `b`s | No solution | 1.29 s | 86 MiB |

These single-run measurements include input, dictionary loading, search, and
output redirected to disk. They were taken on Java 21 with a 1 GiB heap; the
deep case also used a 256 KiB thread stack (`-Xss256k`). Search can still grow
exponentially with the number of rows when many words share compatible prefixes.
