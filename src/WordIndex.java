import java.util.List;
import java.util.Locale;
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

    int size() {
        return size;
    }

    List<String> matching(String prefix) {
        if (prefix.isEmpty()) {
            return words;
        }
        // '{' follows 'z', so prefix + '{' is past every match. subList excludes that bound.
        return words.subList(lowerBound(prefix), lowerBound(prefix + '{'));
    }

    // Find the first index at or after the key in alphabetical order.
    private int lowerBound(String key) {
        int low = 0;
        int high = words.size();
        while (low < high) {
            int mid = low + (high - low) / 2;
            // compareTo is negative if the middle word sorts before the key.
            if (words.get(mid).compareTo(key) < 0) {
                low = mid + 1;
            } else {
                // This word qualifies, but an earlier one might too.
                high = mid;
            }
        }
        return low;
    }
}
