import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

public final class WordSquareTest {
    public static void main(String[] args) throws IOException {
        if (args.length > 1) {
            throw new IllegalArgumentException("Usage: WordSquareTest [challenge-dictionary]");
        }

        WordSquareSolver solver = new WordSquareSolver();
        var twoLetterIndex = new WordIndex(2, Stream.of("aa", "ab", "ba"));
        check(solver.solve(2, "aabb", twoLetterIndex).orElseThrow().equals(List.of("ab", "ba")),
                "A failed first row must not consume letters from later branches.");
        check(solver.solve(2, "aabb", new WordIndex(2, Stream.of("aa", "ab"))).isEmpty(),
                "An impossible square must not return a result.");
        check(solver.solve(2, "aaaa", twoLetterIndex).orElseThrow().equals(List.of("aa", "aa")),
                "Repeated rows are allowed.");
        check(solver.solve(2, "abbb", twoLetterIndex).isEmpty(),
                "A square must use the exact multiplicity of each letter.");
        var unsortedDictionaryIndex = new WordIndex(2, Stream.of(" ba ", "AB", "ab"));
        check(solver.solve(2, "AAbb", unsortedDictionaryIndex).orElseThrow().equals(List.of("ab", "ba")),
                "With two valid squares, choose the first in sorted order regardless of dictionary input order.");
        check(unsortedDictionaryIndex.matching("a").equals(List.of("ab")) && unsortedDictionaryIndex.matching("z").isEmpty(),
                "Prefix lookup must normalize and deduplicate entries and handle a missing prefix.");
        expectException(UnsupportedOperationException.class, () -> unsortedDictionaryIndex.matching("a").clear());

        var indexWithLetterShortage = new WordIndex(2, Stream.of("ab", "ba", "bb"));
        check(solver.solve(2, "abbb", indexWithLetterShortage).orElseThrow().equals(List.of("ab", "bb")),
                "A row that needs too many letters must leave the supply unchanged for the next word tried.");
        var indexWithMissingLaterWord = new WordIndex(3, Stream.of("aaz", "abb", "baz", "bza"));
        check(solver.solve(3, "aaabbbbzz", indexWithMissingLaterWord).orElseThrow().equals(List.of("abb", "baz", "bza")),
                "Rejecting a row with no word for a later row must leave the supply unchanged.");
        var indexWithCompetingPrefixes = new WordIndex(3, Stream.of("abb", "acc", "bca", "cab", "cba"));
        // Both future rows could start with b after abb, but its two b's already use the entire supply.
        check(solver.solve(3, "aaabbcccc", indexWithCompetingPrefixes).orElseThrow().equals(List.of("acc", "cab", "cba")),
                "Rejecting a row that leaves too few letters for its mirror cells must leave the supply unchanged.");
        expectException(IllegalArgumentException.class, () -> solver.solve(2, "aabbb", twoLetterIndex));
        expectException(IllegalArgumentException.class, () -> solver.solve(2, "aáb!", twoLetterIndex));
        expectException(IllegalArgumentException.class, () -> solver.solve(1, "a", twoLetterIndex));
        verifyPrefixBoundaries();
        verifyDiagonalParity(solver);
        WordSquareOracleTest.verify();

        Path dictionary = Files.createTempFile("word-square-test-", ".txt");
        try {
            Files.writeString(dictionary, "A\naa\nab\nba\n");
            verifySquare(dictionary, Set.of("a"), "1", "A");
            verifySquare(dictionary, Set.of("aa", "ab", "ba"), "2", "AAbb");
            verifyOutputFailure(dictionary);
            checkFailure(dictionary, 1, "2", "abbb");
            checkFailure(dictionary, 2, "2", "abc");
            checkFailure(dictionary, 2, "2", "abc!");
            checkFailure(dictionary, 2, "0", "a");
            checkFailure(dictionary, 2, "65536", "a");
            verifyFileInput(dictionary);
            // Malformed UTF-8 can fail while the lazy dictionary stream is consumed.
            Files.write(dictionary, new byte[]{(byte) 0xC3, 0x28});
            checkFailure(dictionary, 2, "1", "a");
        } finally {
            Files.deleteIfExists(dictionary);
        }
        checkFailure(dictionary, 2, "1", "a");
        System.out.println("Local word square tests passed.");

        if (args.length == 1) {
            Path challengeDictionary = Path.of(args[0]);
            Set<String> validWords = Set.copyOf(Files.readAllLines(challengeDictionary));
            verifySquare(challengeDictionary, validWords, "4", "eeeeddoonnnsssrv");
            verifySquare(challengeDictionary, validWords, "4", "aaccdeeeemmnnnoo");
            verifySquare(challengeDictionary, validWords, "5", "aaaeeeefhhmoonssrrrrttttw");
            verifySquare(challengeDictionary, validWords, "5", "aabbeeeeeeeehmosrrrruttvv");
            verifySquare(challengeDictionary, validWords, "7", "aaaaaaaaabbeeeeeeedddddggmmlloooonnssssrrrruvvyyy");
            System.out.println("All five dictionary-backed cases passed.");
        } else {
            System.out.println("Skipped dictionary-backed cases: pass enable1.txt to run them.");
        }
    }

    private static void verifyDiagonalParity(WordSquareSolver solver) {
        var impossiblePuzzle = new WordSquareSolver.Puzzle(2, "abcd");
        var impossiblePuzzleStats = new WordSquareSolver.SearchStats();
        var twoLetterIndex = new WordIndex(2, Stream.of("ab", "bc", "cd"));
        check(solver.solve(impossiblePuzzle, twoLetterIndex, impossiblePuzzleStats).isEmpty()
                        && impossiblePuzzleStats.tooManyOddCountsAtStart && impossiblePuzzleStats.rowWordsTried == 0,
                "Four odd letter counts cannot fit in two diagonal cells.");

        var solvablePuzzle = new WordSquareSolver.Puzzle(3, "aaaaaacde");
        var solvablePuzzleStats = new WordSquareSolver.SearchStats();
        var threeLetterIndex = new WordIndex(3, Stream.of("aaa", "aae", "ada", "caa"));
        // Starting with aaa reserves five a's and leaves four odd counts for two diagonal cells.
        check(solver.solve(solvablePuzzle, threeLetterIndex, solvablePuzzleStats).orElseThrow().equals(List.of("caa", "ada", "aae"))
                        && solvablePuzzleStats.rowsRejectedForTooManyOddCounts > 0,
                "Rejecting a row with too many odd counts must not affect later row choices.");
    }

    private static void verifyPrefixBoundaries() {
        var index = new WordIndex(3, Stream.of("zzz", "azz", "aZa", "aaa", "baa", "az", "a!a"));
        List<String> expectedWords = List.of("aaa", "aza", "azz", "baa", "zzz");
        for (String prefix : List.of("", "a", "az", "b", "z", "ab", "zy")) {
            check(index.matching(prefix).equals(expectedWords.stream().filter(word -> word.startsWith(prefix)).toList()),
                    "Wrong index range for prefix: '" + prefix + "'");
        }
        check(new WordIndex(3, Stream.of("no")).matching("").isEmpty(), "Empty index must have no matches.");
    }

    private static void verifySquare(Path dictionary, Set<String> validWords, String size, String letters) {
        Result result = run(dictionary, size, letters);
        check(result.status() == 0 && result.error().isEmpty(), "Expected success: " + result.error());
        verifyRows(result.output().lines().toList(), validWords, Integer.parseInt(size), letters);
    }

    static void verifyRows(List<String> rows, Set<String> validWords, int dimension, String letters) {
        check(rows.size() == dimension, "Wrong row count.");
        for (String row : rows) {
            check(row.length() == dimension && validWords.contains(row), "Invalid row: " + row);
        }
        for (int column = 0; column < dimension; column++) {
            StringBuilder columnWord = new StringBuilder();
            for (String row : rows) {
                columnWord.append(row.charAt(column));
            }
            check(rows.get(column).contentEquals(columnWord), "Rows and columns must match.");
        }
        check(sortedLetters(String.join("", rows)).equals(sortedLetters(letters)),
                "Square does not use the supplied letters exactly.");
    }

    private static List<Integer> sortedLetters(String letters) {
        return letters.chars().map(Character::toLowerCase).sorted().boxed().toList();
    }

    private static void verifyFileInput(Path dictionary) throws IOException {
        Path puzzle = Files.createTempFile("word-square puzzle ", ".txt");
        try {
            Files.writeString(puzzle, "2\r\nAAbb\r\n");
            check(run("--file", puzzle.toString(), dictionary.toString())
                            .equals(run(dictionary, "2", "AAbb")),
                    "File and positional inputs must produce the same result.");

            for (String malformed : List.of("2\n", "2\naabb\nextra", "two\naabb", "2\naab")) {
                Files.writeString(puzzle, malformed);
                checkInvalidFile(puzzle);
            }
        } finally {
            Files.deleteIfExists(puzzle);
        }
        checkInvalidFile(puzzle);
    }

    private static void verifyOutputFailure(Path dictionary) {
        var error = new ByteArrayOutputStream();
        var failingOutput = new OutputStream() {
            @Override
            public void write(int value) throws IOException {
                throw new IOException("simulated write failure");
            }
        };
        try (var out = new PrintStream(failingOutput, true, StandardCharsets.UTF_8);
             var err = new PrintStream(error, true, StandardCharsets.UTF_8)) {
            int status = WordSquare.run(new String[]{"1", "a", dictionary.toString()}, out, err);
            check(status == 2 && error.toString(StandardCharsets.UTF_8).contains("Could not write square"),
                    "A failed stdout write must return exit status 2 and report the failure on stderr.");
        }
    }

    private static void checkInvalidFile(Path puzzle) {
        Result result = run(puzzle.toString());
        check(result.status() == 2 && result.output().isEmpty() && !result.error().isBlank(),
                "Expected invalid puzzle file to report an error on stderr.");
    }

    private static void checkFailure(Path dictionary, int status, String size, String letters) {
        Result result = run(dictionary, size, letters);
        check(result.status() == status && result.output().isEmpty() && !result.error().isBlank(),
                "Expected exit status " + status + " with an error on stderr.");
    }

    private static Result run(Path dictionary, String size, String letters) {
        return run(size, letters, dictionary.toString());
    }

    private static Result run(String... args) {
        var output = new ByteArrayOutputStream();
        var error = new ByteArrayOutputStream();
        int status = WordSquare.run(args,
                new PrintStream(output, true, StandardCharsets.UTF_8),
                new PrintStream(error, true, StandardCharsets.UTF_8));
        return new Result(status, output.toString(StandardCharsets.UTF_8),
                error.toString(StandardCharsets.UTF_8));
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void expectException(Class<? extends RuntimeException> expected, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException exception) {
            if (expected.isInstance(exception)) {
                return;
            }
            throw new AssertionError("Expected " + expected.getSimpleName(), exception);
        }
        throw new AssertionError("Expected " + expected.getSimpleName());
    }

    private record Result(int status, String output, String error) {}
}
