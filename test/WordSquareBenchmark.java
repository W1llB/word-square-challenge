import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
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
        System.out.printf(Locale.ROOT, "Read %,d dictionary lines in %.2f ms%n", dictionary.size(), readMillis);
        System.out.printf("Median of %d runs after %d warmups; milliseconds per run%n", MEASURED_RUNS, WARMUP_RUNS);
        System.out.printf("%-18s %-12s %12s %12s%n", "Fixture", "Result", "Index (ms)", "Search (ms)");

        for (String name : List.of("5-feast", "6-public", "7-bravado")) {
            List<String> witness = Files.readAllLines(FIXTURES.resolve(name + ".square"));
            char[] cells = String.join("", witness).toCharArray();
            Arrays.sort(cells);
            String letters = new String(cells);
            var puzzle = new WordSquareSolver.Puzzle(witness.size(), letters);
            WordSquareTest.verifyRows(witness, validWords, puzzle.size(), letters);
            benchmark(name, puzzle, true, dictionary, validWords);
        }

        List<String> nearMiss = Files.readAllLines(FIXTURES.resolve("7-near-miss.puzzle"));
        if (nearMiss.size() != 2) {
            throw new IllegalArgumentException("7-near-miss.puzzle must contain exactly two lines.");
        }
        var puzzle = new WordSquareSolver.Puzzle(Integer.parseInt(nearMiss.get(0)), nearMiss.get(1));
        benchmark("7-near-miss", puzzle, false, dictionary, validWords);
    }

    private static void benchmark(String name, WordSquareSolver.Puzzle puzzle, boolean solvable,
                                  List<String> dictionary, Set<String> validWords) {
        var solver = new WordSquareSolver();
        long[] indexTimes = new long[MEASURED_RUNS];
        long[] searchTimes = new long[MEASURED_RUNS];
        for (int run = -WARMUP_RUNS; run < MEASURED_RUNS; run++) {
            long start = System.nanoTime();
            var index = new WordIndex(puzzle.size(), dictionary.stream());
            long indexed = System.nanoTime();
            var result = solver.solve(puzzle, index);
            long finished = System.nanoTime();

            if (result.isPresent() != solvable) {
                throw new AssertionError(name + ": expected " + (solvable ? "a solution" : "no solution"));
            }
            result.ifPresent(rows -> WordSquareTest.verifyRows(rows, validWords, puzzle.size(), puzzle.letters()));
            if (run >= 0) {
                indexTimes[run] = indexed - start;
                searchTimes[run] = finished - indexed;
            }
        }
        System.out.printf(Locale.ROOT, "%-18s %-12s %12.2f %12.2f%n", name, solvable ? "Solved" : "No solution",
                medianMillis(indexTimes), medianMillis(searchTimes));
    }

    private static double medianMillis(long[] times) {
        Arrays.sort(times);
        return times[times.length / 2] / 1_000_000.0;
    }
}
