package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.HaDotNames.HA_DEVICE;
import static org.jboss.jandex.AnnotationTarget.Kind.CLASS;

import java.util.List;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.IndexView;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.runtime.Names;


/**
 * Finds device classes in the index.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class DeviceScanner {

	private static final String ID = "id";

	private DeviceScanner() {
		// Utils, utils, more utils!
	}

	/**
	 * Finds all classes annotated with {@link HaDevice}.
	 *
	 * @param index the index of the application
	 * @return One build item per device class
	 */
	static List<DeviceBuildItem> scan(final IndexView index) {
		return index
			.getAnnotations(HA_DEVICE)
			.stream()
			.filter(DeviceScanner::isOnClass)
			.map(annotation -> device(index, annotation))
			.toList();
	}

	private static boolean isOnClass(final AnnotationInstance annotation) {
		return annotation
			.target()
			.kind() == CLASS;
	}

	private static DeviceBuildItem device(final IndexView index, final AnnotationInstance annotation) {

		final var type = annotation
			.target()
			.asClass();
		
		final var declared = annotation
			.valueWithDefault(index, ID)
			.asString();
		
		final var id = Names.deviceId(declared, type.simpleName());

		return new DeviceBuildItem(type, id, annotation);
	}
}
