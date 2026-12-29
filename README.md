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
javac --release 17 -d out src/*.java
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
javac --release 17 -cp out -d out test/*.java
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

At each step, the existing rows determine the prefix of the next row. The
dictionary index stores an immutable sorted list of words of the right length.
Two binary searches locate the contiguous range that matches the prefix, so
the index doesn't have to store every prefix separately.

Each new row's prefix mirrors the letters above it in its corresponding column,
so it satisfies symmetry with every earlier row. The remaining letter counts
equal the input counts minus the letters in the accepted rows. A candidate uses
letters for the entire row, including its forced prefix. A rejected candidate
restores any counts it changed; backtracking restores the whole removed row.
Once `n` dictionary rows fill all `n²` cells without overspending any letter,
every input letter has been used exactly as often as supplied. A valid solution
can never fail either the prefix check or the letter check, so exhausting the
candidates proves there is no solution for that dictionary.

The grid is a list of strings. Depth-first search keeps one candidate iterator
per level of an explicit stack. Recursion would be simpler for the supplied
sizes; using a stack avoids dependence on the JVM call-stack depth for larger
puzzles, at the cost of managing candidate and rollback state explicitly.

## Performance benchmarks

From the project root after compiling the sources and tests, run:

```sh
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

In one Java 21 run with a 1 GiB heap, the solvable 7 × 7 fixture took about
0.86 s of median search time, versus 10.50 s for the near miss. Median indexing
took about 45–48 ms for both. The near miss has to exhaust the search rather
than stop at the first solution; puzzle size alone does not predict runtime.

## Stress-testing and practical limits

Two synthetic dictionaries complement the real-word benchmarks by isolating
specific limits. For the deep case, use a
single word of 4,500 `a`s and a matching all-`a` puzzle. For the branching cases,
use the eleven 11-letter words with one `b` at each possible position and `a`
everywhere else. A square must use exactly eleven `b`s, but the solver does not
know that up front and has to backtrack for the unsatisfiable input.

| Puzzle | Input letters | Result | Elapsed | Peak RSS |
|---|---|---|---:|---:|
| 4,500 × 4,500, single candidate | 20,250,000 `a`s | Solved | 0.86 s | 141 MiB |
| 11 × 11, multiple solutions | 110 `a`s, 11 `b`s | Solved | 0.22 s | 55 MiB |
| 11 × 11, late failure | 109 `a`s, 12 `b`s | No solution | 0.68 s | 118 MiB |

These single-run measurements include input, dictionary loading, search, and
output redirected to disk. They were taken on Java 21 with a 1 GiB heap; the
deep case also used a 256 KiB thread stack (`-Xss256k`). Search can still grow
exponentially with the number of rows when many words share compatible prefixes.
