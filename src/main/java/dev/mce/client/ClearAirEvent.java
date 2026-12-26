package dev.mce.client;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;

/** Asks whether there may be clouds and the smoke of camp fires; cancelled by what would be hidden behind them. */
public final class ClearAirEvent extends Event implements ICancellableEvent {}
