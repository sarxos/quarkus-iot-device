package com.github.sarxos.ha.mqtt;

/**
 * The application subscribed to the status topic of Home Assistant - at start, and again after
 * every reconnection to the broker. From now on, the application receives the {@code online} that
 * Home Assistant publishes, and its messages go to the broker. Fired asynchronously by
 * {@link StatusSubscriptionWatcher}.
 *
 * @author Bartosz Firyn (sarxos)
 */
record StatusSubscribedEvent() {}
