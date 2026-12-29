import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Random;

final class WordSquareOracleTest {
    static void verify() {
        List<String> allThreeLetterWords = List.of("aaa", "aab", "aba", "abb", "baa", "bab", "bba", "bbb");
        var solver = new WordSquareSolver();
        var random = new Random(42);
        // Each bit selects one word, so the masks cover every possible dictionary subset.
        for (int includedWords = 0; includedWords < (1 << allThreeLetterWords.size()); includedWords++) {
            List<String> dictionary = new ArrayList<>();
            for (int wordIndex = 0; wordIndex < allThreeLetterWords.size(); wordIndex++) {
                if ((includedWords & (1 << wordIndex)) != 0) {
                    dictionary.add(allThreeLetterWords.get(wordIndex));
                }
            }
            List<String> shuffledDictionary = new ArrayList<>(dictionary);
            Collections.shuffle(shuffledDictionary, random);
            var index = new WordIndex(3, shuffledDictionary.stream());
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
        for (String firstRow : sortedWords) {
            for (String secondRow : sortedWords) {
                for (String thirdRow : sortedWords) {
                    boolean isSymmetric = firstRow.charAt(1) == secondRow.charAt(0)
                            && firstRow.charAt(2) == thirdRow.charAt(0)
                            && secondRow.charAt(2) == thirdRow.charAt(1);
                    if (isSymmetric && (firstRow + secondRow + thirdRow).chars()
                            .filter(letter -> letter == 'b').count() == bCount) {
                        return Optional.of(List.of(firstRow, secondRow, thirdRow));
                    }
                }
            }
        }
        return Optional.empty();
    }
}
