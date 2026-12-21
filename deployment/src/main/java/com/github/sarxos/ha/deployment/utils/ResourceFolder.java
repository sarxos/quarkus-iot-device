package com.github.sarxos.ha.deployment.utils;

import static java.util.stream.Collectors.joining;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.BiConsumer;
import java.util.stream.StreamSupport;

import io.quarkus.runtime.util.ClassPathUtils;


/**
 * A folder in the resources of this module, for example the files of the service panel. The build
 * copies all files of a folder into the application, so a new file needs no change in Java.
 *
 * @author Bartosz Firyn (sarxos)
 * @param name name of the folder, for example {@code ha-panel}
 */
public record ResourceFolder(String name) {

	/**
	 * Runs the action for every file in the folder and in the folders under it. The folder is a
	 * directory in this project, and an entry of a JAR in a released extension.
	 *
	 * @param action the action, it gets the name in the folder and the bytes of the file
	 */
	public void forEachFile(final BiConsumer<String, byte[]> action) {

		final var loader = ResourceFolder.class.getClassLoader();

		try {
			ClassPathUtils.consumeAsPaths(loader, name, folder -> walk(folder, action));
		} catch (final IOException e) {
			throw new UncheckedIOException("Cannot read the files in " + name, e);
		}
	}

	/**
	 * Runs the action for every file under one folder.
	 *
	 * @param folder the folder
	 * @param action the action, it gets the name in the folder and the bytes of the file
	 */
	private static void walk(final Path folder, final BiConsumer<String, byte[]> action) {
		try (final var paths = Files.walk(folder)) {

			final var files = paths
				.filter(Files::isRegularFile)
				.sorted()
				.toList();

			for (final var file : files) {

				final var name = name(folder, file);
				final var content = Files.readAllBytes(file);

				action.accept(name, content);
			}

		} catch (final IOException e) {
			throw new UncheckedIOException("Cannot read the files in " + folder, e);
		}
	}

	/**
	 * Returns the name of a file inside the folder, with a slash between folders on every system.
	 *
	 * @param folder the folder
	 * @param file the file in it
	 * @return Name of the file, for example {@code components/App.js}
	 */
	private static String name(final Path folder, final Path file) {

		final var relative = folder.relativize(file);
		final var parts = StreamSupport.stream(relative.spliterator(), false);

		return parts
			.map(Path::toString)
			.collect(joining("/"));
	}
}
