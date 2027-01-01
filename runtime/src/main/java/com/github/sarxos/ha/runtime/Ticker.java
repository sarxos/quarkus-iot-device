package com.github.sarxos.ha.runtime;

import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import org.apache.commons.lang3.exception.ExceptionUtils;

import com.github.sarxos.ha.api.Tick;
import com.github.sarxos.ha.api.TimeService;

import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.StartupEvent;
import io.quarkus.scheduler.Scheduled;
import io.quarkus.scheduler.ScheduledExecution;
import jakarta.annotation.Priority;
import jakarta.enterprise.event.Event;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Fires {@link Tick} events. The only scheduled job of the framework.
 */
@Singleton
public class Ticker {

	/**
	 * Number of the last tick. The first tick gets 1. The scheduler thread and a direct call of
	 * {@link #fire()} (for example from a test) can change it. Each change is under the registry
	 * lock, and the atomic type makes the number safe to read on each thread.
	 */
	private final AtomicLong sequence = new AtomicLong();

	/**
	 * Sends the ticks to all observers of {@link Tick}, for example the sampling sensors.
	 */
	@Inject
	Event<Tick> ticks;

	/**
	 * Gives the time of the tick.
	 */
	@Inject
	TimeService time;

	/**
	 * Gives the lock. Each tick runs in one registry transaction, so it never mixes with commands
	 * or value changes, and the computed sensors are computed once at the end of the tick.
	 */
	@Inject
	DeviceRegistry registry;

	/**
	 * Gives the tick period, which goes into each tick.
	 */
	@Inject
	IotDeviceConfig config;

	/**
	 * Fires a tick every {@code quarkus.iot-device.tick.period}. Skipped until the application has
	 * started, and when ticks are disabled, for example by the test kit.
	 */
	@Scheduled(
		every = "${quarkus.iot-device.tick.period:1s}",
		delayed = "${quarkus.iot-device.tick.period:1s}",
		skipExecutionIf = Disabled.class)
	void tick() {
		fire();
	}

	/**
	 * Fires the next tick now, under the registry lock. When an observer fails, the transaction
	 * still ends in the usual way, so the computed sensors of all devices get the samples of this
	 * tick. Only then the failure goes to the caller.
	 */
	public void fire() {

		final var failure = new AtomicReference<Throwable>();

		registry.transaction(() -> {
			try {
				fireNext();
			} catch (final RuntimeException | StackOverflowError | LinkageError e) {
				failure.set(e);
			}
		});

		final var error = failure.get();

		if (error != null) {
			ExceptionUtils.rethrow(error);
		}
	}

	/**
	 * Makes the next tick and sends it to the observers, first to the framework and then to the
	 * application, see {@link TickPriority}. Runs inside the registry transaction.
	 */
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
	 * Skips ticks when disabled, and also until every startup observer has run. The scheduler
	 * starts before Reactive Messaging connects its emitters and before the transports finish
	 * announcing, so an early tick would reach half initialised beans.
	 */
	@Singleton
	public static class Disabled implements Scheduled.SkipPredicate {

		/**
		 * True after the last startup observer ran, false again at shutdown. Volatile, because the
		 * startup thread writes it and the scheduler thread reads it.
		 */
		private volatile boolean running;

		/**
		 * Indicates whether ticks are enabled. The test kit disables them, so tests fire ticks by
		 * hand.
		 */
		@Inject
		IotDeviceConfig config;

		/**
		 * Lets the ticks run. Priority {@code Integer.MAX_VALUE} makes this observer the last at
		 * startup.
		 *
		 * @param event the startup event
		 */
		void onStart(@Observes @Priority(Integer.MAX_VALUE) final StartupEvent event) {
			running = true;
		}

		/**
		 * Stops the ticks before other beans shut down. Priority {@code 0} makes this observer run
		 * before the observers with the default priority.
		 *
		 * @param event the shutdown event
		 */
		void onStop(@Observes @Priority(0) final ShutdownEvent event) {
			running = false;
		}

		/**
		 * Makes the scheduler skip the tick.
		 *
		 * @param execution the scheduled execution
		 * @return True when the application does not run or ticks are disabled
		 */
		@Override
		public boolean test(final ScheduledExecution execution) {

			if (!running) {
				return true;
			}

			return !tickEnabled();
		}

		/**
		 * Reads from the configuration if ticks are enabled.
		 *
		 * @return True when ticks are enabled
		 */
		private boolean tickEnabled() {
			return config
				.tick()
				.enabled();
		}
	}
}
