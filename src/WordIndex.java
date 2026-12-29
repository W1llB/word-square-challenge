import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Stream;

final class WordIndex {
    private static final Pattern ASCII_WORD = Pattern.compile("[A-Za-z]+");

    private final int size;
    private final List<String> words;

    WordIndex(int size, Stream<String> dictionary) {
        if (size <= 0) {
            throw new IllegalArgumentException("Word size must be positive.");
        }
        this.size = size;
        // Lowercase before deduplication so case variants count as the same word.
        // Sorting puts words with the same prefix next to each other.
        words = dictionary.map(String::strip)
                .filter(word -> word.length() == size && ASCII_WORD.matcher(word).matches())
                .map(word -> word.toLowerCase(Locale.ROOT))
                .distinct()
                .sorted()
                .toList();
    }

    private WordIndex(int size, List<String> sortedWords) {
        this.size = size;
        this.words = sortedWords;
    }

    int size() {
        return size;
    }

    WordIndex filtered(Predicate<String> keepWord) {
        // Filtering preserves the sorted order and leaves the original index intact.
        return new WordIndex(size, words.stream().filter(keepWord).toList());
    }

    boolean hasMatch(String prefix) {
        // If the first word at or after the prefix doesn't match, no later word can.
        int firstPossibleMatch = lowerBound(prefix);
        return firstPossibleMatch < words.size() && words.get(firstPossibleMatch).startsWith(prefix);
    }

    List<String> matching(String prefix) {
        if (prefix.isEmpty()) {
            return words;
        }
        // '{' follows 'z', so prefix + '{' is past every match. subList excludes that bound.
        return words.subList(lowerBound(prefix), lowerBound(prefix + '{'));
    }

    // Find the first index at or after the search key in alphabetical order.
    private int lowerBound(String searchKey) {
        int low = 0;
        int high = words.size();
        while (low < high) {
            int mid = low + (high - low) / 2;
            // compareTo is negative if the middle word sorts before the search key.
            if (words.get(mid).compareTo(searchKey) < 0) {
                low = mid + 1;
            } else {
                // This word qualifies, but an earlier one might too.
                high = mid;
            }
        }
        return low;
    }
}
