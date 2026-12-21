package com.github.sarxos.ha.mqtt;

/**
 * Where the application serves the AsyncAPI document. The build decides it, because the path is
 * next to the service panel and depends on the HTTP paths of the application. It is a synthetic
 * singleton bean, which exists only in a build that serves the document.
 *
 * @author Bartosz Firyn (sarxos)
 * @param path path from the HTTP root path, for example {@code /q/ha/asyncapi.json}
 */
public record AsyncApiLocation(String path) {}
