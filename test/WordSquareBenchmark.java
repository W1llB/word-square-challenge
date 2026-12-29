import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

public final class WordSquareBenchmark {
    private static final Path FIXTURES = Path.of("test", "fixtures", "performance");
    private static final int WARMUP_RUNS = 3;
    private static final int MEASURED_RUNS = 7;

    public static void main(String[] args) throws IOException {
        if (args.length > 1) {
            throw new IllegalArgumentException("Usage: WordSquareBenchmark [dictionary-file]");
        }
        Path dictionaryFile = Path.of(args.length == 0 ? "enable1.txt" : args[0]);
        long start = System.nanoTime();
        List<String> dictionary = Files.readAllLines(dictionaryFile);
        double readMillis = (System.nanoTime() - start) / 1_000_000.0;
        Set<String> validWords = dictionary.stream()
                .map(line -> line.strip().toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());
        List<Fixture> fixtures = loadFixtures(validWords);
        System.out.printf(Locale.ROOT, "Read %,d dictionary lines in %.2f ms%n", dictionary.size(), readMillis);
        System.out.printf("Median of %d runs after %d warmups; milliseconds per run%n", MEASURED_RUNS, WARMUP_RUNS);
        System.out.printf("%-18s %-12s %12s %12s%n", "Fixture", "Result", "Index (ms)", "Search (ms)");
        for (Fixture fixture : fixtures) {
            benchmark(fixture, dictionary, validWords);
        }

        // Run diagnostics separately so their work doesn't affect the timing samples.
        System.out.println("\nUntimed search diagnostics (one run per fixture)");
        for (Fixture fixture : fixtures) {
            diagnose(fixture, dictionary, validWords);
        }
    }

    private static List<Fixture> loadFixtures(Set<String> validWords) throws IOException {
        List<Fixture> fixtures = new ArrayList<>();
        for (String name : List.of("5-feast", "6-public", "7-bravado")) {
            List<String> knownSolution = Files.readAllLines(FIXTURES.resolve(name + ".square"));
            char[] puzzleLetters = String.join("", knownSolution).toCharArray();
            Arrays.sort(puzzleLetters);
            String letters = new String(puzzleLetters);
            var puzzle = new WordSquareSolver.Puzzle(knownSolution.size(), letters);
            WordSquareTest.verifyRows(knownSolution, validWords, puzzle.size(), letters);
            fixtures.add(new Fixture(name, puzzle, true));
        }

        List<String> nearMiss = Files.readAllLines(FIXTURES.resolve("7-near-miss.puzzle"));
        if (nearMiss.size() != 2) {
            throw new IllegalArgumentException("7-near-miss.puzzle must contain exactly two lines.");
        }
        var puzzle = new WordSquareSolver.Puzzle(Integer.parseInt(nearMiss.get(0)), nearMiss.get(1));
        fixtures.add(new Fixture("7-near-miss", puzzle, false));
        return fixtures;
    }

    private static void benchmark(Fixture fixture, List<String> dictionary, Set<String> validWords) {
        var puzzle = fixture.puzzle();
        var solver = new WordSquareSolver();
        long[] indexTimes = new long[MEASURED_RUNS];
        long[] searchTimes = new long[MEASURED_RUNS];
        for (int run = -WARMUP_RUNS; run < MEASURED_RUNS; run++) {
            long start = System.nanoTime();
            var index = new WordIndex(puzzle.size(), dictionary.stream());
            long indexFinished = System.nanoTime();
            var result = solver.solve(puzzle, index);
            long searchFinished = System.nanoTime();

            verifyResult(fixture, result, validWords);
            if (run >= 0) {
                indexTimes[run] = indexFinished - start;
                searchTimes[run] = searchFinished - indexFinished;
            }
        }
        System.out.printf(Locale.ROOT, "%-18s %-12s %12.2f %12.2f%n", fixture.name(),
                fixture.solvable() ? "Solved" : "No solution", medianMillis(indexTimes), medianMillis(searchTimes));
    }

    private static void diagnose(Fixture fixture, List<String> dictionary, Set<String> validWords) {
        var index = new WordIndex(fixture.puzzle().size(), dictionary.stream());
        var stats = new WordSquareSolver.SearchStats();
        var result = new WordSquareSolver().solve(fixture.puzzle(), index, stats);
        verifyResult(fixture, result, validWords);
        if (stats.tooManyOddCountsAtStart) {
            System.out.println(fixture.name() + ": rejected before search (too many odd counts for the diagonal)");
            return;
        }
        long rowsRejected = stats.rowsRejectedForLetterShortage + stats.rowsRejectedForTooManyOddCounts
                + stats.rowsRejectedForMissingNextWord + stats.rowsRejectedForMissingLaterWord;
        int finalRow = result.isPresent() ? 1 : 0;
        if (stats.rowWordsTried != rowsRejected + stats.rowsAcceptedForFurtherSearch + finalRow) {
            throw new AssertionError(fixture.name() + ": search counters did not account for every row tried");
        }

        System.out.printf(Locale.ROOT, "%s: %,d of %,d indexed words fit the puzzle's supply%n",
                fixture.name(), stats.wordsThatFitSupply, index.matching("").size());
        System.out.printf(Locale.ROOT, "  Row words tried: %,d; rows kept for further search: %,d%n",
                stats.rowWordsTried, stats.rowsAcceptedForFurtherSearch);
        System.out.printf(Locale.ROOT,
                "  Rows rejected: %,d not enough letters, %,d too many odd letter counts%n",
                stats.rowsRejectedForLetterShortage, stats.rowsRejectedForTooManyOddCounts);
        System.out.printf(Locale.ROOT,
                "                 %,d no word for the next row, %,d no word for a later row%n",
                stats.rowsRejectedForMissingNextWord, stats.rowsRejectedForMissingLaterWord);
        System.out.printf(Locale.ROOT, "  Prefixes checked for later rows: %,d%n", stats.laterRowPrefixesChecked);
    }

    private static void verifyResult(Fixture fixture, Optional<List<String>> result, Set<String> validWords) {
        if (result.isPresent() != fixture.solvable()) {
            throw new AssertionError(fixture.name() + ": expected " + (fixture.solvable() ? "a solution" : "no solution"));
        }
        var puzzle = fixture.puzzle();
        result.ifPresent(rows -> WordSquareTest.verifyRows(rows, validWords, puzzle.size(), puzzle.letters()));
    }

    private static double medianMillis(long[] times) {
        Arrays.sort(times);
        return times[times.length / 2] / 1_000_000.0;
    }

    private record Fixture(String name, WordSquareSolver.Puzzle puzzle, boolean solvable) {}
}
