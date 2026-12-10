package com.gmail.aydinov.sergey.simple_debugger_plugin.core.interfaces;

import com.gmail.aydinov.sergey.simple_debugger_plugin.core.inspection.HandlerContext;
import com.gmail.aydinov.sergey.simple_debugger_plugin.event.ui_event.AbstractUIEvent;

@FunctionalInterface
public interface UIEventHandler {
	/**
	 * Handles a UI event.
	 *
	 * @param event the UI event
	 * @return true if the snapshot and UI should be refreshed after handling
	 */
	boolean handle(HandlerContext context, AbstractUIEvent event);
}
