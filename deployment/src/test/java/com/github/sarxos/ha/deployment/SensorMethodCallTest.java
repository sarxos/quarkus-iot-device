package com.github.sarxos.ha.deployment;

import static jakarta.interceptor.Interceptor.Priority.APPLICATION;
import static java.lang.annotation.ElementType.METHOD;
import static java.lang.annotation.ElementType.TYPE;
import static java.lang.annotation.RetentionPolicy.RUNTIME;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.annotation.Retention;
import java.lang.annotation.Target;
import java.util.Arrays;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.Computing;
import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.StateUnavailableException;
import com.github.sarxos.ha.runtime.DeviceRegistry;
import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.logging.Log;
import io.quarkus.test.QuarkusExtensionTest;
import jakarta.annotation.Priority;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import jakarta.interceptor.AroundInvoke;
import jakarta.interceptor.Interceptor;
import jakarta.interceptor.InterceptorBinding;
import jakarta.interceptor.InvocationContext;


/**
 * A call of a sensor method returns the value of its entity. Only the sampler or the evaluator of
 * the sensor runs the body.
 */
class SensorMethodCallTest {

	private static final EntityAddress FLOW = new EntityAddress("split", "flow");

	private static final int ROUNDS = 1_000_000;

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(
			Flowmeter.class,
			Split.class,
			Reader.class,
			Counted.class,
			CountingInterceptor.class,
			Base.class,
			Child.class))
		.overrideConfigKey("quarkus.iot-device.tick.enabled", "false");

	/**
	 * Hardware of the test. It counts the reads, so a test sees each IO.
	 */
	@Singleton
	public static class Flowmeter {

		volatile double value = 4;

		volatile int reads;

		double read() {
			reads++;
			return value;
		}
	}

	@InterceptorBinding
	@Retention(RUNTIME)
	@Target({ TYPE, METHOD })
	public @interface Counted {
		// Marks methods counted by the interceptor of the author.
	}

	/**
	 * Interceptor of the author. It counts the calls it sees.
	 */
	@Counted
	@Interceptor
	@Priority(APPLICATION)
	public static class CountingInterceptor {

		static volatile int calls;

		@AroundInvoke
		Object count(final InvocationContext context) throws Exception {
			calls++;
			return context.proceed();
		}
	}

	@HaDevice(
		id = "split",
		name = "Split")
	static class Split {

		@Inject
		Flowmeter flowmeter;

		volatile int flowCalls;

		volatile int doubledCalls;

		volatile int countCalls;

		volatile int fixedCalls;

		volatile StackTraceElement[] trace;

		@Sampling(every = "1s")
		@Sensor(name = "Flow")
		double flow() {
			flowCalls++;
			return flowmeter.read();
		}

		@Computing
		@Sensor(name = "Doubled")
		double doubled() {
			doubledCalls++;
			return flow() * 2;
		}

		@Sampling(every = "1s")
		@Sensor(name = "Report")
		String report() {
			return "doubled=" + doubled();
		}

		@Sampling(every = "1s")
		@Sensor(name = "Count")
		long count() {

			countCalls++;

			try {
				return count() + 1;
			} catch (final StateUnavailableException e) {
				return 1;
			}
		}

		@Counted
		@Sampling(every = "1s")
		@Sensor(name = "Timed")
		double timed() {
			return 5;
		}

		@Computing
		@Sensor(name = "Broken")
		double broken() {
			throw new IllegalStateException("Never computes");
		}

		@Sampling(every = "1s")
		@Sensor(name = "Traced")
		double traced() {
			trace = new Throwable().getStackTrace();
			return 1;
		}

		@Sampling(every = "1s")
		@Sensor(name = "Fixed")
		final double fixed() {
			fixedCalls++;
			return 7;
		}
	}

	/**
	 * Base class with a sampling sensor method, the device class overrides it.
	 */
	abstract static class Base {

		@Sampling(every = "1s")
		@Sensor(name = "Level")
		double level() {
			return 1;
		}
	}

	@HaDevice(
		id = "child",
		name = "Child")
	static class Child extends Base {

		volatile int levelCalls;

		@Override
		double level() {
			levelCalls++;
			return 2;
		}
	}

	/**
	 * Other bean, calls the sensor methods from outside of the device.
	 */
	@Singleton
	public static class Reader {

		@Inject
		Split split;

		@Inject
		Child child;

		double flow() {
			return split.flow();
		}

		double broken() {
			return split.broken();
		}

		double fixed() {
			return split.fixed();
		}

		double level() {
			return child.level();
		}

		double timed() {
			return split.timed();
		}
	}

	@Inject
	DeviceProbe<Split> probe;

	@Inject
	DeviceProbe<Child> childProbe;

	@Inject
	Split split;

	@Inject
	Child child;

	@Inject
	Flowmeter flowmeter;

	@Inject
	Reader reader;

	@Inject
	DeviceRegistry registry;

	/**
	 * A computed sensor that calls a sampling method gets the last sample, does no IO,
	 * and is computed again after a new sample.
	 */
	@Test
	void test_computedSensorReadsSamplingMethodWithoutIo() {

		flowmeter.value = 4;
		probe.tick();

		assertThat(flowmeter.reads).isEqualTo(split.flowCalls);
		probe.expect("doubled", 8.0);

		flowmeter.value = 5;
		probe.tick();

		assertThat(flowmeter.reads).isEqualTo(split.flowCalls);
		probe.expect("doubled", 10.0);
	}

	/**
	 * A sampling sensor that calls a computed sensor method gets its value, and the body of
	 * the computed sensor does not run.
	 */
	@Test
	void test_samplingSensorReadsComputedMethodWithoutComputing() {

		flowmeter.value = 3;
		probe.tick();

		final var doubledCalls = split.doubledCalls;

		probe.tick();

		assertThat(split.doubledCalls).isEqualTo(doubledCalls);
		probe.expect("report", "doubled=6.0");
	}

	/**
	 * A call from another bean returns the value, without IO and without computing.
	 */
	@Test
	void test_callFromOtherBeanReturnsValue() {

		flowmeter.value = 6;
		probe.tick();

		final var reads = flowmeter.reads;
		final var flowCalls = split.flowCalls;
		final var doubledCalls = split.doubledCalls;

		assertThat(reader.flow()).isEqualTo(6.0);
		assertThat(split.doubled()).isEqualTo(12.0);
		assertThat(flowmeter.reads).isEqualTo(reads);
		assertThat(split.flowCalls).isEqualTo(flowCalls);
		assertThat(split.doubledCalls).isEqualTo(doubledCalls);
	}

	/**
	 * An override is the value of every call of the method, also in the body of a computed
	 * sensor. The release shows a fresh reading.
	 */
	@Test
	void test_overrideIsValueOfEveryCall() {

		flowmeter.value = 2;
		probe
			.tick()
			.hold("flow", 50.0);

		assertThat(reader.flow()).isEqualTo(50.0);
		assertThat(split.flow()).isEqualTo(50.0);
		probe.expect("doubled", 100.0);

		flowmeter.value = 9;
		probe.release("flow");

		assertThat(reader.flow()).isEqualTo(9.0);
		probe.expect("doubled", 18.0);
	}

	/**
	 * A call of the method in its own body returns the previous value, once per sample,
	 * without recursion.
	 */
	@Test
	void test_ownCallReturnsPreviousValue() {

		probe.tick();

		final long first = probe.get("count");
		final var calls = split.countCalls;

		probe.tick();

		assertThat(split.countCalls).isEqualTo(calls + 1);
		probe.expect("count", first + 1);
	}

	/**
	 * A call before the first value throws, also for a primitive return type.
	 */
	@Test
	void test_callWithoutValueThrows() {
		assertThatThrownBy(reader::broken)
			.isInstanceOf(StateUnavailableException.class)
			.hasMessageContaining("split.broken");
	}

	/**
	 * The interceptor of the author runs around the body, not around a read.
	 */
	@Test
	void test_interceptorOfAuthorRunsAroundBody() {

		probe.tick();

		final var calls = CountingInterceptor.calls;

		assertThat(reader.timed()).isEqualTo(5.0);
		assertThat(CountingInterceptor.calls).isEqualTo(calls);

		probe.tick();

		assertThat(CountingInterceptor.calls).isEqualTo(calls + 1);
	}

	/**
	 * The stack trace of the body has the method of the author and its line.
	 */
	@Test
	void test_stackTraceShowsMethodOfAuthor() {

		probe.tick();

		final var frame = Arrays
			.stream(split.trace)
			.filter(element -> element.getMethodName().equals("traced"))
			.filter(element -> element.getClassName().equals(Split.class.getName()))
			.findFirst()
			.orElseThrow();

		assertThat(frame.getFileName()).isEqualTo("SensorMethodCallTest.java");
		assertThat(frame.getLineNumber()).isPositive();
	}

	/**
	 * A final sensor method is intercepted too. A private sensor method fails the build, as
	 * before, see {@link InvalidEntityMethodTest}.
	 */
	@Test
	void test_finalMethodIsIntercepted() {

		probe.tick();

		final var calls = split.fixedCalls;

		assertThat(reader.fixed()).isEqualTo(7.0);
		assertThat(split.fixedCalls).isEqualTo(calls);
	}

	/**
	 * An override of a sensor method in the device class is intercepted, so it does not go
	 * around the split.
	 */
	@Test
	void test_overrideInSubclassIsIntercepted() {

		childProbe.tick();

		final var calls = child.levelCalls;

		assertThat(reader.level()).isEqualTo(2.0);
		assertThat(child.levelCalls).isEqualTo(calls);
	}

	/**
	 * The cost of a call of a sensor method from another bean, against a read of its entity.
	 * The numbers go to the log. The test checks only that the call is not much slower than the
	 * read, so a slow machine does not fail it.
	 */
	@Test
	void test_costOfCall() {

		probe.tick();

		final var state = registry
			.findEntity(FLOW)
			.orElseThrow();

		// The first rounds warm up both paths, so the measured rounds run compiled code.

		measure(reader::flow);
		measure(state::get);

		final var callNanos = measure(reader::flow);
		final var readNanos = measure(state::get);

		final var message = "A call of a sensor method takes %s ns, a read of its entity takes %s ns";

		Log.infof(message, callNanos, readNanos);

		final var limit = Math.max(readNanos, 1) * 100;

		assertThat(callNanos).isLessThan(limit);
	}

	/**
	 * Measures the mean time of one call.
	 *
	 * @param call the call to measure
	 * @return Mean time of one call in nanoseconds
	 */
	private static long measure(final Supplier<?> call) {

		final var start = System.nanoTime();

		for (var i = 0; i < ROUNDS; i++) {
			call.get();
		}

		final var elapsed = System.nanoTime() - start;

		return elapsed / ROUNDS;
	}
}
