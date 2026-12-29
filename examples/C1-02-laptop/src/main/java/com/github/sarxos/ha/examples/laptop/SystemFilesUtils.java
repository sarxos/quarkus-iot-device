package com.github.sarxos.ha.examples.laptop;

import static java.nio.file.Files.readAllLines;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.List;


/**
 * Utility class that reads the content of files.
 */
final class SystemFilesUtils {

	private SystemFilesUtils() {
		// Files for everyone, babe!
	}

	/**
	 * Returns all lines of a file.
	 *
	 * @param file the file
	 * @return Lines of the file
	 */
	static List<String> readLines(final Path file) {
		try {
			return readAllLines(file);
		} catch (final IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/**
	 * Returns the first line of a file. Most of the files have only one.
	 *
	 * @param file the file
	 * @return First line, without white space around it
	 */
	static String readFirstLine(final Path file) {
		return readLines(file)
			.getFirst()
			.strip();
	}
}
