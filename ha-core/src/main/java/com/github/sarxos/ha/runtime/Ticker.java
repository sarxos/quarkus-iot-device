package com.github.sarxos.ha.runtime;

import java.util.concurrent.atomic.AtomicLong;

import com.github.sarxos.ha.api.Tick;
import com.github.sarxos.ha.api.TimeService;

import io.quarkus.scheduler.Scheduled;
import io.quarkus.scheduler.ScheduledExecution;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Fires {@link Tick} events. The only scheduled job of the framework.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
public class Ticker {

	private final AtomicLong sequence = new AtomicLong();

	@Inject
	Event<Tick> ticks;

	@Inject
	TimeService time;

	@Inject
	DeviceRegistry registry;

	@Inject
	HaConfig config;

	/**
	 * Fires a tick every {@code ha.tick.period}. Skipped until the application has started, and
	 * when ticks are disabled, for example by the test kit.
	 */
	@Scheduled(
		every = "${ha.tick.period:1s}",
		delayed = "${ha.tick.period:1s}",
		skipExecutionIf = Disabled.class)
	void tick() {
		fire();
	}

	/**
	 * Fires the next tick now, under the registry lock.
	 */
	public void fire() {
		registry.atomically(this::fireNext);
	}

	private void fireNext() {

		final var at = time.now();
		final var number = sequence.incrementAndGet();
		final var period = config
			.tick()
			.period();
		final var tick = new Tick(at, number, period);

		ticks.fire(tick);
	}

	/**
	 * Skips ticks when disabled.
	 */
	@Singleton
	public static class Disabled implements Scheduled.SkipPredicate {

		@Inject
		HaConfig config;

		@Override
		public boolean test(final ScheduledExecution execution) {
			return !tickEnabled();
		}

		private boolean tickEnabled() {
			return config
				.tick()
				.enabled();
		}
	}
}
