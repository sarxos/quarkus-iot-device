package com.github.sarxos.ha.examples.multipledevices;

import static com.github.sarxos.ha.api.StateClass.MEASUREMENT;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.State;


/**
 * The first device of the application. It shows how busy the processor is.
 *
 * @see Disk
 */
@HaDevice(
	name = "Processor",
	manufacturer = "sarxos",
	model = "MD-CPU")
public class Processor {

	/**
	 * Used power of the processor. {@link Disk} also has a sensor with this name. They do not
	 * collide, because the identifier of an entity starts with the identifier of its device -
	 * {@code sensor.processor_usage} and {@code sensor.disk_usage}.
	 */
	@Sampling(every = "5s")
	@Sensor(
		name = "Usage",
		unit = "%",
		stateClass = MEASUREMENT,
		icon = "mdi:cpu-64-bit")
	State<Long> usage = Source.of(Computer::processorUsage);
}
