/**
 * Formats a value like Home Assistant does on the wire - ON or OFF for a boolean.
 */
export function formatValue(value) {

	if (value === true) {
		return 'ON';
	}
	if (value === false) {
		return 'OFF';
	}

	return String(value);
}

/**
 * Tells whether an entity has a value. A sensor has none before its first read.
 */
export function hasValue(entity) {
	return entity.value !== undefined && entity.value !== null;
}

/**
 * Describes an entity in short words, for example "temperature, measurement, every 30s".
 */
export function formatDetails(entity) {

	const hasRange = entity.min !== undefined && entity.max !== undefined;
	const details = [
		entity.device_class,
		entity.state_class,
		hasRange && `${entity.min} - ${entity.max}`,
		entity.every && `every ${entity.every}`,
		entity.computed && 'computed'
	];

	return details
		.filter(Boolean)
		.join(', ');
}

/**
 * Counts entities in words, for example "1 entity" or "3 entities".
 */
export function formatCount(count) {
	return count === 1 ? '1 entity' : `${count} entities`;
}
