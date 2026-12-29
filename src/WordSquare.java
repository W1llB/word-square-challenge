import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

public final class WordSquare {
    public static void main(String[] args) {
        System.exit(run(args, System.out, System.err));
    }

    static int run(String[] args, PrintStream out, PrintStream err) {
        boolean hasFileFlag = args.length > 0 && args[0].equals("--file");
        if (args.length == 0 || args.length > 3 || (hasFileFlag && args.length < 2)) {
            err.println("Usage: WordSquare <size> <letters> [dictionary-file]");
            err.println("       WordSquare <puzzle-file>");
            err.println("       WordSquare --file <puzzle-file> [dictionary-file]");
            return 2;
        }

        String sizeText = args[0];
        String letters;
        // A lone argument is a puzzle file; --file also allows a custom dictionary.
        if (hasFileFlag || args.length == 1) {
            String puzzleFile = hasFileFlag ? args[1] : args[0];
            try (BufferedReader reader = Files.newBufferedReader(Path.of(puzzleFile))) {
                sizeText = reader.readLine();
                letters = reader.readLine();
                if (sizeText == null || letters == null || reader.readLine() != null) {
                    err.println("Puzzle file must contain exactly two lines: size, then letters.");
                    return 2;
                }
                sizeText = sizeText.strip();
                letters = letters.strip();
            } catch (IOException | InvalidPathException exception) {
                err.println("Could not read puzzle file: " + exception.getMessage());
                return 2;
            }
        } else {
            letters = args[1];
        }

        int size;
        try {
            size = Integer.parseInt(sizeText);
        } catch (NumberFormatException exception) {
            err.println("Size must be a positive integer.");
            return 2;
        }

        WordSquareSolver.Puzzle puzzle;
        try {
            puzzle = new WordSquareSolver.Puzzle(size, letters);
        } catch (IllegalArgumentException exception) {
            err.println(exception.getMessage());
            return 2;
        }

        String dictionaryFile = args.length == 3 ? args[2] : "enable1.txt";
        WordIndex dictionaryIndex;
        try (Stream<String> dictionaryLines = Files.lines(Path.of(dictionaryFile))) {
            dictionaryIndex = new WordIndex(size, dictionaryLines);
        } catch (IOException | UncheckedIOException | InvalidPathException exception) {
            err.println("Could not read dictionary: " + exception.getMessage());
            return 2;
        }

        Optional<List<String>> square = new WordSquareSolver().solve(puzzle, dictionaryIndex);
        if (square.isEmpty()) {
            err.println("No solution.");
            return 1;
        }

        square.orElseThrow().forEach(out::println);
        // PrintStream records write failures instead of throwing an IOException.
        if (out.checkError()) {
            err.println("Could not write square to stdout.");
            return 2;
        }
        return 0;
    }
}
