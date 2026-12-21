package com.github.sarxos.ha.deployment.utils;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.util.Properties;


/**
 * An npm package that this module has as a Maven dependency from mvnpm.org, for example Vue. The
 * build copies single files of it into the application, so the application does not get the whole
 * package.
 *
 * @author Bartosz Firyn (sarxos)
 * @param groupId Maven group, for example {@code org.mvnpm}
 * @param artifactId Maven artifact, for example {@code vue}
 * @param folder folder of the package in the JAR, below {@code _static}, for example {@code vue}
 */
public record MvnpmPackage(
	String groupId,
	String artifactId,
	String folder) {

	/**
	 * Resource with the version of a package. The parameters are the group and the artifact.
	 */
	private static final String POM = "META-INF/maven/%s/%s/pom.properties";

	/**
	 * Resource of one file of a package. The parameters are the folder, the version and the file.
	 */
	private static final String FILE = "META-INF/resources/_static/%s/%s/%s";

	/**
	 * Reads one file of the package. The version is a part of the path in the JAR, so it is read
	 * first. Thus a new version needs a change only in {@code pom.xml}.
	 *
	 * @param file the path of the file in the package, for example {@code dist/vue.global.js}
	 * @return Bytes of the file
	 * @throws IllegalStateException when the dependency or the file is missing
	 */
	public byte[] read(final String file) {

		final var version = version();
		final var path = FILE.formatted(folder, version, file);

		return resource(path);
	}

	/**
	 * Reads the version of the package.
	 *
	 * @return Version, for example {@code 3.5.48}
	 */
	private String version() {

		final var properties = new Properties();
		final var path = POM.formatted(groupId, artifactId);
		final var pom = resource(path);
		final var text = new String(pom, UTF_8);

		try (final var reader = new StringReader(text)) {
			properties.load(reader);
		} catch (final IOException e) {
			throw new UncheckedIOException("Cannot read " + path, e);
		}

		return properties.getProperty("version");
	}

	/**
	 * Reads a resource from the class path of the build.
	 *
	 * @param path the path of the resource
	 * @return Bytes of the resource
	 * @throws IllegalStateException when the resource is missing
	 */
	private byte[] resource(final String path) {

		final var loader = MvnpmPackage.class.getClassLoader();

		try (final var stream = loader.getResourceAsStream(path)) {

			if (stream == null) {
				throw new IllegalStateException("""
					The Home Assistant extension needs %s from its dependency %s:%s, but it is \
					missing.""".formatted(path, groupId, artifactId));
			}

			return stream.readAllBytes();

		} catch (final IOException e) {
			throw new UncheckedIOException("Cannot read " + path, e);
		}
	}
}
