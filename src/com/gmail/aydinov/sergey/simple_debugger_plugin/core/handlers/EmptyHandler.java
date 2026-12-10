package com.gmail.aydinov.sergey.simple_debugger_plugin.core.handlers;

import com.gmail.aydinov.sergey.simple_debugger_plugin.core.inspection.HandlerContext;
import com.gmail.aydinov.sergey.simple_debugger_plugin.core.interfaces.UIEventHandler;
import com.gmail.aydinov.sergey.simple_debugger_plugin.event.ui_event.AbstractUIEvent;

public class EmptyHandler implements UIEventHandler {
	@Override
	public boolean handle(HandlerContext uiEventContext, AbstractUIEvent uIEvent) {
		// TODO Auto-generated method stub
		return false;
	}
}
