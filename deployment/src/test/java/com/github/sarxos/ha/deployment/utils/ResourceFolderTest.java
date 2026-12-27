package com.github.sarxos.ha.deployment.utils;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;


/**
 * The files of a folder come from a directory in this project and from a JAR, as in a released
 * extension. The names have a slash between folders.
 */
class ResourceFolderTest {

	@Test
	void test_readsFilesOfDirectoryAndItsFolders() {

		final var files = read("ha-panel");

		assertThat(files).containsKeys("index.html", "components/DeviceCard.js");
		assertThat(files.values()).allSatisfy(content -> assertThat(content).isNotEmpty());
	}

	@Test
	void test_readsFilesOfJar() {

		final var files = read("META-INF/maven/org.apache.commons/commons-text");

		assertThat(files).containsOnlyKeys("pom.properties", "pom.xml");
	}

	@Test
	void test_readsNothingFromMissingFolder() {
		assertThat(read("missing-folder")).isEmpty();
	}

	/**
	 * Reads all files of a folder.
	 *
	 * @param name name of the folder
	 * @return Bytes of the files by name
	 */
	private static Map<String, byte[]> read(final String name) {

		final var files = new LinkedHashMap<String, byte[]>();

		new ResourceFolder(name).forEachFile(files::put);

		return files;
	}
}
