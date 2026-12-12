/**
 * the api for other plugins
 *
 * <p>get it with {@code Bukkit.getServicesManager().load(ServerGoalsApi.class)} and listen to
 * the events in {@link me.ichiban.servergoals.api.event}, nothing is null unless its
 * marked, and only call it from the main thread
 */
@NullMarked
package me.ichiban.servergoals.api;

import org.jspecify.annotations.NullMarked;
