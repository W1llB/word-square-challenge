import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

final class WordSquareSolver {
    private static final int ALPHABET_SIZE = 26;

    Optional<List<String>> solve(int size, String letters, WordIndex dictionaryIndex) {
        return solve(new Puzzle(size, letters), dictionaryIndex);
    }

    Optional<List<String>> solve(Puzzle puzzle, WordIndex dictionaryIndex) {
        return solve(puzzle, dictionaryIndex, null);
    }

    Optional<List<String>> solve(Puzzle puzzle, WordIndex dictionaryIndex, SearchStats stats) {
        if (puzzle.size() != dictionaryIndex.size()) {
            throw new IllegalArgumentException("Puzzle size must match the dictionary index size.");
        }

        String letters = puzzle.letters();
        int[] availableLetters = new int[ALPHABET_SIZE];
        for (int i = 0; i < letters.length(); i++) {
            availableLetters[letterIndex(letters.charAt(i))]++;
        }
        // Off-diagonal letters are used in pairs, so each odd count needs a diagonal cell.
        int oddLetterCounts = 0;
        for (int count : availableLetters) {
            oddLetterCounts += count % 2; // The remainder is 1 for an odd count, 0 for even.
        }
        if (oddLetterCounts > puzzle.size()) {
            if (stats != null) {
                stats.tooManyOddCountsAtStart = true;
            }
            return Optional.empty();
        }

        WordIndex wordsThatFitSupply = dictionaryIndex.filtered(word -> fitsOriginalSupply(word, availableLetters));
        List<String> firstRowChoices = wordsThatFitSupply.matching("");
        if (stats != null) {
            stats.wordsThatFitSupply = firstRowChoices.size();
        }
        // Skip extra lookahead if there's at most one word to try at each depth.
        boolean checkLaterPrefixes = firstRowChoices.size() > 1;

        // Available letters exclude both placed cells and their reserved mirrors.
        int[] lettersLeftIfPlaced = new int[availableLetters.length];

        List<String> rows = new ArrayList<>();
        // Keep an iterator at each depth so backtracking can resume at the next candidate.
        Deque<Iterator<String>> rowChoicesByDepth = new ArrayDeque<>();
        rowChoicesByDepth.push(firstRowChoices.iterator());
        while (!rowChoicesByDepth.isEmpty()) {
            Iterator<String> rowChoices = rowChoicesByDepth.peek();
            if (!rowChoices.hasNext()) {
                // This depth is exhausted; undo the row that led here, unless we're at the root.
                rowChoicesByDepth.pop();
                if (!rows.isEmpty()) {
                    String removedWord = rows.remove(rows.size() - 1);
                    int removedRowIndex = rows.size();
                    int diagonalSlot = letterIndex(removedWord.charAt(removedRowIndex));
                    restoreRowAndMirrorLetters(removedWord, removedRowIndex, availableLetters);
                    oddLetterCounts += oddCountChange(availableLetters[diagonalSlot]);
                }
                continue;
            }

            String rowWord = rowChoices.next();
            if (stats != null) {
                stats.rowWordsTried++;
            }
            int rowIndex = rows.size();
            System.arraycopy(availableLetters, 0, lettersLeftIfPlaced, 0, availableLetters.length);
            if (!tryBudgetRowAndMirrors(rowWord, rowIndex, lettersLeftIfPlaced)) {
                if (stats != null) {
                    stats.rowsRejectedForLetterShortage++;
                }
                continue;
            }

            int nextRow = rowIndex + 1;
            // Mirror reservations use pairs. Only the diagonal changes the number of odd counts.
            int diagonalSlot = letterIndex(rowWord.charAt(rowIndex));
            int oddCountsAfterPlacement = oddLetterCounts + oddCountChange(lettersLeftIfPlaced[diagonalSlot]);
            if (oddCountsAfterPlacement > puzzle.size() - nextRow) {
                if (stats != null) {
                    stats.rowsRejectedForTooManyOddCounts++;
                }
                continue;
            }

            // Try the row without committing its reservations yet.
            rows.add(rowWord);
            if (rows.size() == puzzle.size()) {
                // All cells are filled without overspending any letter, so none can be left over.
                return Optional.of(List.copyOf(rows));
            }
            List<String> nextRowChoices = wordsThatFitSupply.matching(columnPrefix(rows, nextRow));
            // A missing prefix rules out the branch, even if it belongs to a later row.
            if (nextRowChoices.isEmpty()) {
                if (stats != null) {
                    stats.rowsRejectedForMissingNextWord++;
                }
                rows.remove(rows.size() - 1);
                continue;
            }
            if (checkLaterPrefixes && !laterRowsHaveMatches(rows, wordsThatFitSupply, stats)) {
                if (stats != null) {
                    stats.rowsRejectedForMissingLaterWord++;
                }
                rows.remove(rows.size() - 1);
                continue;
            }

            if (stats != null) {
                stats.rowsAcceptedForFurtherSearch++;
            }
            System.arraycopy(lettersLeftIfPlaced, 0, availableLetters, 0, availableLetters.length);
            oddLetterCounts = oddCountsAfterPlacement;
            rowChoicesByDepth.push(nextRowChoices.iterator());
        }
        return Optional.empty();
    }

    private boolean laterRowsHaveMatches(List<String> rows, WordIndex wordsThatFitSupply, SearchStats stats) {
        // The next row was checked already. Every later row also needs a possible prefix.
        for (int column = rows.size() + 1; column < wordsThatFitSupply.size(); column++) {
            if (stats != null) {
                stats.laterRowPrefixesChecked++;
            }
            if (!wordsThatFitSupply.hasMatch(columnPrefix(rows, column))) {
                return false;
            }
        }
        return true;
    }

    private String columnPrefix(List<String> rows, int column) {
        StringBuilder prefix = new StringBuilder(rows.size());
        // Read down the column: those letters must start the corresponding row.
        for (String row : rows) {
            prefix.append(row.charAt(column));
        }

        return prefix.toString();
    }

    private boolean fitsOriginalSupply(String word, int[] supply) {
        int[] needed = new int[supply.length];
        for (int i = 0; i < word.length(); i++) {
            int slot = letterIndex(word.charAt(i));
            if (++needed[slot] > supply[slot]) {
                return false;
            }
        }
        return true;
    }

    private boolean tryBudgetRowAndMirrors(String word, int row, int[] available) {
        // The prefix was reserved by earlier rows. The diagonal is one cell;
        // each letter to its right also commits a matching cell in a future row.
        int diagonalSlot = letterIndex(word.charAt(row));
        if (--available[diagonalSlot] < 0) {
            return false;
        }
        for (int column = row + 1; column < word.length(); column++) {
            int slot = letterIndex(word.charAt(column));
            available[slot] -= 2;
            if (available[slot] < 0) {
                return false;
            }
        }
        return true;
    }

    private void restoreRowAndMirrorLetters(String word, int row, int[] available) {
        // Leave the prefix reservations in place: they belong to earlier rows.
        available[letterIndex(word.charAt(row))]++;
        for (int column = row + 1; column < word.length(); column++) {
            available[letterIndex(word.charAt(column))] += 2;
        }
    }

    private int oddCountChange(int updatedCount) {
        // Changing a count by one flips its parity: even loses an odd count; odd gains one.
        return updatedCount % 2 == 0 ? -1 : 1;
    }

    private static int letterIndex(char letter) {
        // Inputs are normalised to ASCII a–z. Their consecutive values map to slots 0–25.
        return letter - 'a';
    }

    // Optional counters for one untimed diagnostic solve, not used by the CLI.
    static final class SearchStats {
        boolean tooManyOddCountsAtStart;
        int wordsThatFitSupply;
        long rowWordsTried;
        long rowsRejectedForLetterShortage;
        long rowsRejectedForTooManyOddCounts;
        long rowsRejectedForMissingNextWord;
        long rowsRejectedForMissingLaterWord;
        long laterRowPrefixesChecked;
        long rowsAcceptedForFurtherSearch;
    }

    record Puzzle(int size, String letters) {
        Puzzle {
            // Widen before multiplying so a large size can't overflow an int.
            if (size <= 0 || letters == null || (long) size * size != letters.length()
                    || !letters.matches("[A-Za-z]+")) {
                throw new IllegalArgumentException("Provide a positive size and exactly size × size ASCII letters.");
            }
            letters = letters.toLowerCase(Locale.ROOT);
        }
    }
}
