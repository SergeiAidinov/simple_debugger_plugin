package com.gmail.aydinov.sergey.simple_debugger_plugin.core.interfaces;

import org.eclipse.ui.texteditor.ITextEditor;

import com.sun.jdi.Location;

public interface CurrentLineHighlighter {
	void highlight(ITextEditor editor, int lineNumber);

	void clearHighlight(ITextEditor editor);

	void highlight(Location location);
}
