import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

final class WordSquareSolver {
    Optional<List<String>> solve(int size, String letters, WordIndex words) {
        return solve(new Puzzle(size, letters), words);
    }

    Optional<List<String>> solve(Puzzle puzzle, WordIndex words) {
        if (puzzle.size() != words.size()) {
            throw new IllegalArgumentException("Puzzle size must match the dictionary index size.");
        }

        String letters = puzzle.letters();
        // The puzzle normalises letters to a–z, so subtracting 'a' gives a slot from 0 to 25.
        int[] remaining = new int[26];
        for (int i = 0; i < letters.length(); i++) {
            remaining[letters.charAt(i) - 'a']++;
        }

        List<String> rows = new ArrayList<>();
        Deque<Iterator<String>> pending = new ArrayDeque<>();
        pending.push(words.matching("").iterator());
        // Keep an iterator at each depth so backtracking can resume at the next candidate.
        while (!pending.isEmpty()) {
            Iterator<String> candidates = pending.peek();
            if (!candidates.hasNext()) {
                // This depth is exhausted; undo the row that led here, unless we're at the root.
                pending.pop();
                if (!rows.isEmpty()) {
                    restore(rows.remove(rows.size() - 1), remaining, puzzle.size());
                }
                continue;
            }

            String candidate = candidates.next();
            if (!consume(candidate, remaining)) {
                continue;
            }
            rows.add(candidate);
            if (rows.size() == puzzle.size()) {
                // All cells are filled without overspending any letter, so none can be left over.
                return Optional.of(List.copyOf(rows));
            }
            pending.push(words.matching(nextPrefix(rows)).iterator());
        }
        return Optional.empty();
    }

    private String nextPrefix(List<String> rows) {
        int depth = rows.size();
        StringBuilder prefix = new StringBuilder(depth);
        // Read down the next column: those letters must start the corresponding row.
        for (String row : rows) {
            prefix.append(row.charAt(depth));
        }

        return prefix.toString();
    }

    private boolean consume(String word, int[] remaining) {
        // The forced prefix occupies new cells too, so charge the entire row.
        for (int i = 0; i < word.length(); i++) {
            if (--remaining[word.charAt(i) - 'a'] < 0) {
                // Undo only the letters tried so far, including the failed decrement.
                restore(word, remaining, i + 1);
                return false;
            }
        }
        return true;
    }

    private void restore(String word, int[] remaining, int count) {
        for (int i = 0; i < count; i++) {
            remaining[word.charAt(i) - 'a']++;
        }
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
