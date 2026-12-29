package com.github.sarxos.ha.examples.multipledevices;

import static com.github.sarxos.ha.api.StateClass.MEASUREMENT;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.State;


/**
 * The second device of the application. It shows how full the disk is. One more class with
 * {@link HaDevice} is all that a second device needs.
 *
 * @see Processor
 */
@HaDevice(
	name = "Disk",
	manufacturer = "sarxos",
	model = "MD-DISK")
public class Disk {

	/**
	 * Used space of the disk. It changes slowly, so one reading a minute is enough. Every device
	 * has its own pace, also when both read the same bean.
	 */
	@Sampling(every = "1m")
	@Sensor(
		name = "Usage",
		unit = "%",
		stateClass = MEASUREMENT,
		icon = "mdi:harddisk")
	State<Long> usage = Source.of(Computer::diskUsage);
}
