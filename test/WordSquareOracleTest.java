import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Random;

final class WordSquareOracleTest {
    static void verify() {
        List<String> universe = List.of("aaa", "aab", "aba", "abb", "baa", "bab", "bba", "bbb");
        var solver = new WordSquareSolver();
        var random = new Random(42);
        for (int mask = 0; mask < (1 << universe.size()); mask++) {
            List<String> dictionary = new ArrayList<>();
            for (int i = 0; i < universe.size(); i++) {
                if ((mask & (1 << i)) != 0) {
                    dictionary.add(universe.get(i));
                }
            }
            List<String> shuffled = new ArrayList<>(dictionary);
            Collections.shuffle(shuffled, random);
            var index = new WordIndex(3, shuffled.stream());
            for (int bCount = 0; bCount <= 9; bCount++) {
                String letters = "a".repeat(9 - bCount) + "b".repeat(bCount);
                var expected = bruteForce(dictionary, bCount);
                var actual = solver.solve(3, letters, index);
                if (!expected.equals(actual)) {
                    throw new AssertionError("Dictionary " + dictionary + ", letters " + letters
                            + ": expected " + expected + ", got " + actual);
                }
            }
        }
    }

    private static Optional<List<String>> bruteForce(List<String> sortedWords, int bCount) {
        // Enumerate complete triples; don't use the production index or its pruning rules.
        for (String first : sortedWords) {
            for (String second : sortedWords) {
                for (String third : sortedWords) {
                    if (first.charAt(1) == second.charAt(0) && first.charAt(2) == third.charAt(0)
                            && second.charAt(2) == third.charAt(1)
                            && (first + second + third).chars().filter(letter -> letter == 'b').count() == bCount) {
                        return Optional.of(List.of(first, second, third));
                    }
                }
            }
        }
        return Optional.empty();
    }
}
