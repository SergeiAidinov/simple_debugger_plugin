package com.gmail.aydinov.sergey.simple_debugger_plugin.abstraction;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.eclipse.core.resources.IMarker;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.debug.core.IBreakpointManager;
import org.eclipse.debug.core.model.IBreakpoint;

import com.gmail.aydinov.sergey.simple_debugger_plugin.core.DebuggerContext;
import com.gmail.aydinov.sergey.simple_debugger_plugin.logging.SimpleDebuggerLogger;
import com.sun.jdi.AbsentInformationException;
import com.sun.jdi.Location;
import com.sun.jdi.ReferenceType;
import com.sun.jdi.VMDisconnectedException;
import com.sun.jdi.request.BreakpointRequest;
import com.sun.jdi.request.EventRequestManager;

/**
 * Representation of breakpoints in the target application.
 *
 * • single collection • pending = BreakpointRequest == null • proper VM cleanup
 * • ClassPrepareEvent support
 * <p>
 * Author: Sergei Aidinov <br>
 * Email: <a href="mailto:sergey.aydinov@gmail.com">sergey.aydinov@gmail.com</a>
 * </p>
 */
public class TargetApplicationBreakpointRepresentation implements BreakpointSubscriber {
	private static TargetApplicationBreakpointRepresentation INSTANCE;
	private final IBreakpointManager breakpointManager;
	private final Set<BreakpointWrapper> breakpoints = ConcurrentHashMap.newKeySet();

	private TargetApplicationBreakpointRepresentation(IBreakpointManager breakpointManager) {
		this.breakpointManager = Objects.requireNonNull(breakpointManager, "IBreakpointManager must not be null");
	}

	/**
	 * Creates the singleton with the specified IBreakpointManager.
	 */
	public static synchronized TargetApplicationBreakpointRepresentation getInstanceFor(
			IBreakpointManager breakpointManager) {
		if (INSTANCE != null) {
			throw new IllegalStateException("TargetApplicationBreakpointRepresentation has already been created");
		}
		INSTANCE = new TargetApplicationBreakpointRepresentation(breakpointManager);
		return INSTANCE;
	}

	/**
	 * Returns the previously created singleton.
	 */
	public static TargetApplicationBreakpointRepresentation getInstance() {
		if (INSTANCE == null) {
			throw new IllegalStateException("TargetApplicationBreakpointRepresentation has not been created yet");
		}
		return INSTANCE;
	}
	// ======================================================================
	// BreakpointSubscriber
	// ======================================================================

	@Override
	public synchronized void addBreakepoint(IBreakpoint iBreakpoint) {
		if (Objects.isNull(iBreakpoint))
			return;
		if (DebuggerContext.context().isInTerminalState())
	        return;
		if (breakpoints.stream().anyMatch(b -> b.getBreakpoint().equals(iBreakpoint)))
			return;
		Optional<Location> locationOptional = findLocation(iBreakpoint);
		if (locationOptional.isPresent()) {
			BreakpointRequest breakpointRequest = TargetVirtualMachineRepresentation.getInstance().getVirtualMachine()
					.eventRequestManager().createBreakpointRequest(locationOptional.get());
			breakpointRequest.enable();
			breakpoints.add(new BreakpointWrapper(iBreakpoint, breakpointRequest));
		} else {
			// Class is not loaded yet
			breakpoints.add(new BreakpointWrapper(iBreakpoint, null));
		}
	}

	@Override
	public synchronized void deleteBreakepoint(IBreakpoint iBreakpoint) {
		if (DebuggerContext.context().isInTerminalState())
	        return;
		BreakpointWrapper toDelete = null;
		for (BreakpointWrapper wrapper : breakpoints) {
			if (wrapper.getBreakpoint().equals(iBreakpoint)) {
				toDelete = wrapper;
				try {
					iBreakpoint.setEnabled(false);
				} catch (CoreException e) {
					e.printStackTrace();
				}
				EventRequestManager erm = TargetVirtualMachineRepresentation.getInstance().getVirtualMachine()
						.eventRequestManager();
				for (BreakpointRequest br : erm.breakpointRequests()) {
					if (br.equals(wrapper.getBreakpointRequest())) {
						erm.deleteEventRequest(br);
					}
				}
			}
		}
		if (toDelete != null)
			breakpoints.remove(toDelete);
	}

	@Override
	public synchronized void changeBreakpoint(IBreakpoint iBreakpoint) {
		if (DebuggerContext.context().isInTerminalState())
	        return;
		deleteBreakepoint(iBreakpoint);
		addBreakepoint(iBreakpoint);
	}
	// ======================================================================
	// Lifecycle
	// ======================================================================

	public synchronized void onClassPrepared(ReferenceType referenceType) {
		for (BreakpointWrapper wrapper : breakpoints) {
			if (wrapper.getBreakpointRequest() != null)
				continue;
			IBreakpoint iBreakpoint = wrapper.getBreakpoint();
			String typeName = getTypeName(iBreakpoint);
			if (!Objects.equals(typeName, referenceType.name()))
				continue;
			Optional<Location> locationOptional = findLocation(iBreakpoint);
			if (locationOptional.isEmpty())
				continue;
			BreakpointRequest br = TargetVirtualMachineRepresentation.getInstance().getVirtualMachine()
					.eventRequestManager().createBreakpointRequest(locationOptional.get());
			br.enable();
			wrapper.setBreakpointRequest(br);
		}
	}

	public synchronized void refreshBreakpoints() {
		if (DebuggerContext.context().isInTerminalState())
	        return;
		SimpleDebuggerLogger.info("=== REFRESH BREAKPOINTS STARTED ===");
		for (BreakpointWrapper wrapper : breakpoints) {
			deleteJdiRequest(wrapper);
		}
		breakpoints.clear();
		IBreakpoint[] eclipseBreakpoints = breakpointManager.getBreakpoints();
		SimpleDebuggerLogger.info("ECLIPSE BREAKPOINTS COUNT: " + eclipseBreakpoints.length);
		for (IBreakpoint breakpoint : eclipseBreakpoints) {
			try {
				SimpleDebuggerLogger.info("ECLIPSE BREAKPOINT: enabled=" + breakpoint.isEnabled() + ", type="
						+ getTypeName(breakpoint) + ", line=" + getLineNumber(breakpoint));
			} catch (CoreException e) {
				SimpleDebuggerLogger.error("Cannot read breakpoint state", e);
			}
			addBreakepoint(breakpoint);
		}
		SimpleDebuggerLogger.info("REGISTERED BREAKPOINTS COUNT: " + breakpoints.size());
		for (BreakpointWrapper wrapper : breakpoints) {
			SimpleDebuggerLogger.info("REGISTERED BREAKPOINT: type=" + getTypeName(wrapper.getBreakpoint()) + ", line="
					+ getLineNumber(wrapper.getBreakpoint()) + ", JDI REQUEST="
					+ (wrapper.getBreakpointRequest() == null ? "NULL" : "CREATED"));
		}
		SimpleDebuggerLogger.info("=== REFRESH BREAKPOINTS FINISHED ===");
	}

	public synchronized void refreshPendingBreakpoints() {
		if (DebuggerContext.context().isInTerminalState())
	        return;
		try {
			for (BreakpointWrapper wrapper : breakpoints) {
				// Do not touch already registered JDI requests.
				if (wrapper.getBreakpointRequest() != null)
					continue;
				Optional<Location> locationOptional = findLocation(wrapper.getBreakpoint());
				if (locationOptional.isEmpty())
					continue;
				BreakpointRequest br = TargetVirtualMachineRepresentation.getInstance().getVirtualMachine()
						.eventRequestManager().createBreakpointRequest(locationOptional.get());
				br.enable();
				wrapper.setBreakpointRequest(br);
				SimpleDebuggerLogger.info("PENDING BREAKPOINT ACTIVATED: type=" + getTypeName(wrapper.getBreakpoint())
						+ ", line=" + getLineNumber(wrapper.getBreakpoint()));
			}
		} catch (VMDisconnectedException e) {
			SimpleDebuggerLogger.info("VM disconnected. Pending breakpoint monitoring stopped.");
		}
	}
	// ======================================================================
	// Helpers
	// ======================================================================

	private void deleteJdiRequest(BreakpointWrapper wrapper) {
		BreakpointRequest br = wrapper.getBreakpointRequest();
		if (br != null) {
			try {
				br.disable();
				TargetVirtualMachineRepresentation.getInstance().getVirtualMachine().eventRequestManager()
						.deleteEventRequest(br);
			} catch (Exception ignored) {
			}
			wrapper.setBreakpointRequest(null);
		}
	}

	private Optional<Location> findLocation(IBreakpoint iBreakpoint) {
		String className = getTypeName(iBreakpoint);
		int line = getLineNumber(iBreakpoint);
		if (className == null || line < 0)
			return Optional.empty();
		List<ReferenceType> classes = TargetVirtualMachineRepresentation.getInstance().getVirtualMachine()
				.classesByName(className);
		SimpleDebuggerLogger.info("FIND LOCATION: class=" + className + ", loaded classes count=" + classes.size());
		if (classes.isEmpty())
			return Optional.empty();
		ReferenceType referenceType = classes.get(0);
		try {
			return referenceType.locationsOfLine(line).stream().findFirst();
		} catch (AbsentInformationException e) {
			return Optional.empty();
		}
	}

	// Marker helpers
	private String getTypeName(IBreakpoint iBreakpoint) {
		try {
			IMarker marker = iBreakpoint.getMarker();
			if (marker != null)
				return marker.getAttribute("org.eclipse.jdt.debug.core.typeName", (String) null);
		} catch (Exception ignored) {
		}
		return null;
	}

	private int getLineNumber(IBreakpoint iBreakpoint) {
		try {
			IMarker marker = iBreakpoint.getMarker();
			if (marker != null)
				return marker.getAttribute(IMarker.LINE_NUMBER, -1);
		} catch (Exception ignored) {
		}
		return -1;
	}
}