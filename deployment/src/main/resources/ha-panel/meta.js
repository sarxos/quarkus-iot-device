/**
 * Returns a value that the build wrote into the page.
 *
 * @param {string} name the name of the meta element
 * @returns {string} the value, empty when the build left it empty
 */
export function meta(name) {
	return document
		.querySelector(`meta[name="${name}"]`)
		.getAttribute('content');
}
