package com.github.sarxos.ha.mqtt;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.commons.lang3.Strings;


/**
 * Finds the entities that are in Home Assistant, but no longer in the code.
 * <p>
 * Each entity has a retained discovery config on the broker. When an entity is removed from the
 * code, nothing removes its config, and Home Assistant still shows the entity. All entities of
 * the application share one availability topic, so while the application runs, Home Assistant
 * shows such an orphan as available, with its last retained value.
 * <p>
 * The detector collects the retained configs of the application that the broker sends after the
 * subscription, until the restore window ends. Then {@link #drain(Set)} selects the orphans. The
 * discovery topic does not contain the application name, so the owner of a config is found by
 * its availability topic, see {@link DiscoveredEntity#isOwnedBy(String)}. The caller collects
 * only own configs, so the configs of other applications are not kept and not touched.
 * <p>
 * Thread safe, because configs, the start and ticks come on different threads. Collecting and
 * draining are atomic together, so nothing is added after the drain.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class OrphanDetector {

	/**
	 * Own configs received so far, by config topic, in the order of arrival.
	 */
	private final Map<String, DiscoveredEntity> discovered = new LinkedHashMap<>();

	/**
	 * End of the collection. At this time the orphans are selected.
	 */
	private Instant deadline = Instant.MIN;

	/**
	 * True after {@link #start(Instant)}. Configs that come before the start are collected too,
	 * but the orphans are selected only after the start.
	 */
	private boolean isStarted;

	/**
	 * True after {@link #drain(Set)} or {@link #cancel()}. Later configs are the own publications
	 * of the application and are ignored.
	 */
	private boolean isDrained;

	/**
	 * Starts the detection. The configs are collected until the deadline.
	 *
	 * @param deadline end of the collection, usually the end of the restore window
	 */
	synchronized void start(final Instant deadline) {
		this.deadline = deadline;
		this.isStarted = true;
	}

	/**
	 * Tells whether configs are still collected. After the drain or the cancel, the caller can
	 * skip the parsing of a config, because the config is ignored.
	 *
	 * @return True until the drain or the cancel
	 */
	synchronized boolean isCollecting() {
		return !isDrained;
	}

	/**
	 * Collects a retained discovery config of the application. Ignored after the drain or the
	 * cancel.
	 *
	 * @param entity the config topic, and the availability and state topics from its payload
	 */
	synchronized void collect(final DiscoveredEntity entity) {
		if (!isDrained) {
			discovered.put(entity.configTopic(), entity);
		}
	}

	/**
	 * Tells whether the collection is over, so the orphans can be selected.
	 *
	 * @param now current time
	 * @return True once, from the deadline until the drain or the cancel
	 */
	synchronized boolean isOver(final Instant now) {
		return isStarted && !isDrained && !now.isBefore(deadline);
	}

	/**
	 * Selects the orphans and ends the collection.
	 *
	 * @param knownConfigTopics discovery topics of all entities in the code
	 * @return Collected configs whose topic belongs to no entity in the code
	 */
	synchronized List<DiscoveredEntity> drain(final Set<String> knownConfigTopics) {

		final var orphans = discovered
			.values()
			.stream()
			.filter(entity -> !knownConfigTopics.contains(entity.configTopic()))
			.toList();

		discovered.clear();
		isDrained = true;

		return orphans;
	}

	/**
	 * Ends the collection without selecting the orphans, when the selection failed. Nothing is
	 * removed, and the detection does not start again. Does nothing after the drain.
	 */
	synchronized void cancel() {
		discovered.clear();
		isDrained = true;
	}

	/**
	 * A retained discovery config, with the fields that tell its owner and its state.
	 *
	 * @param configTopic the discovery topic of the config
	 * @param availabilityTopic the availability topic from the payload, may be {@code null}
	 * @param stateTopic the state topic from the payload, may be {@code null}
	 */
	record DiscoveredEntity(
		String configTopic,
		String availabilityTopic,
		String stateTopic) {

		/**
		 * Tells whether the config belongs to the application with the availability topic.
		 *
		 * @param availability availability topic of the application
		 * @return True when the availability topic of the config is the same
		 */
		boolean isOwnedBy(final String availability) {
			return Strings.CS.equals(availabilityTopic, availability);
		}
	}
}
