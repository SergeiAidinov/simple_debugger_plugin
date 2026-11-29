package com.gmail.aydinov.sergey.simple_debugger_plugin.core;

import java.io.IOException;
import java.net.Socket;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

import org.eclipse.debug.core.DebugPlugin;
import org.eclipse.debug.core.IBreakpointManager;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Shell;

import com.gmail.aydinov.sergey.simple_debugger_plugin.DebugConfiguration;
import com.gmail.aydinov.sergey.simple_debugger_plugin.abstraction.TargetApplicationBreakpointRepresentation;
import com.gmail.aydinov.sergey.simple_debugger_plugin.abstraction.TargetVirtualMachineRepresentation;
import com.gmail.aydinov.sergey.simple_debugger_plugin.abstraction.data_model.TargetApplicationRepresentation;
import com.gmail.aydinov.sergey.simple_debugger_plugin.core.DebuggerContext.SimpleDebuggerStatus;
import com.gmail.aydinov.sergey.simple_debugger_plugin.core.interfaces.BreakpointSubscriberRegistrar;
import com.gmail.aydinov.sergey.simple_debugger_plugin.core.interfaces.DebugSession;
import com.gmail.aydinov.sergey.simple_debugger_plugin.core.interfaces.OnWorkflowReadyListener;
import com.gmail.aydinov.sergey.simple_debugger_plugin.event.SimpleDebuggerEventTypes.SimpleDebuggerEventType;
import com.gmail.aydinov.sergey.simple_debugger_plugin.event.collectors.DebugEventCollector;
import com.gmail.aydinov.sergey.simple_debugger_plugin.event.collectors.SimpleDebuggerEventCollector;
import com.gmail.aydinov.sergey.simple_debugger_plugin.event.debug_event.DebugEvent;
import com.gmail.aydinov.sergey.simple_debugger_plugin.event.ui_event.UIEvent;
import com.gmail.aydinov.sergey.simple_debugger_plugin.logging.SimpleDebuggerLogger;
import com.gmail.aydinov.sergey.simple_debugger_plugin.ui.window.MainWindow;
import com.gmail.aydinov.sergey.simple_debugger_plugin.ui.window.SimpleDebugerWindowsManager;
import com.sun.jdi.AbsentInformationException;
import com.sun.jdi.Bootstrap;
import com.sun.jdi.Location;
import com.sun.jdi.Method;
import com.sun.jdi.ReferenceType;
import com.sun.jdi.VirtualMachine;
import com.sun.jdi.connect.Connector;
import com.sun.jdi.connect.LaunchingConnector;
import com.sun.jdi.event.BreakpointEvent;
import com.sun.jdi.event.ClassPrepareEvent;
import com.sun.jdi.event.Event;
import com.sun.jdi.event.EventQueue;
import com.sun.jdi.event.EventSet;
import com.sun.jdi.event.VMStartEvent;
import com.sun.jdi.request.BreakpointRequest;
import com.sun.jdi.request.ClassPrepareRequest;
import com.sun.jdi.request.EventRequestManager;

/**
 * Coordinates the execution flow of a JDI-based debugging process.
 * <p>
 * This class is responsible for:
 * <ul>
 * <li>launching and attaching to the target JVM,</li>
 * <li>preparing initial breakpoints (e.g. at {@code main}),</li>
 * <li>running the JDI event loop,</li>
 * <li>starting a {@link DebugSession} when a breakpoint is hit.</li>
 * </ul>
 *
 * <p>
 * This class is <strong>not</strong> a debug session. A debug session is
 * represented by {@link DebugSession} and is created per breakpoint hit.
 * </p>
 *
 * <p>
 * No UI state is managed directly by this class. Any UI-related operations are
 * delegated to other components and executed asynchronously on the UI thread.
 * </p>
 *
 * <p>
 * Global debugger state transitions are tracked via {@link DebuggerContext} and
 * {@link DebuggerContext.SimpleDebuggerStatus}.
 * </p>
 *
 * @author Sergei Aidinov <br>
 *         Email: <a href=
 *         "mailto:sergey.aydinov@gmail.com">sergey.aydinov@gmail.com</a>
 *         </p>
 * @see DebugSession
 * @see TargetVirtualMachineRepresentation
 * @see TargetApplicationRepresentation
 */
public class SimpleDebuggerWorkFlow {

	private final IBreakpointManager breakpointManager; // do NOT remove
	private final BreakpointSubscriberRegistrar breakpointListener; // do NOT remove

	private SimpleDebuggerWorkFlow(IBreakpointManager breakpointManager,
			BreakpointSubscriberRegistrar breakpointListener, DebugConfiguration debugConfiguration) {
		this.breakpointManager = breakpointManager;
		this.breakpointListener = breakpointListener;
		TargetApplicationRepresentation.getInstanceFor(breakpointManager, breakpointListener, debugConfiguration);
	}

	/** Starts the debug workflow */
	public void debug(String mainClassName) {
		prepareDebug(TargetVirtualMachineRepresentation.getInstance().getVirtualMachine().eventQueue(), mainClassName);
		if (!DebuggerContext.context().getStatus().equals(SimpleDebuggerStatus.DEBUG_SESSION_PREPARED)) {
			Display.getDefault().asyncExec(() -> {
				Shell shell = Display.getDefault().getActiveShell();
				MessageDialog.openError(shell, "Debug Startup Failed", "Failed to start the debug session.");
			});
			DebuggerContext.context().setStatus(SimpleDebuggerStatus.DEBUGGER_WILL_NOT_START);
			return;
		}
		SimpleDebuggerLogger.info("DEBUGGER STARTED");
		DebuggerContext.context().setStatus(SimpleDebuggerStatus.DEBUGGER_STARTED);
		startBreakpointMonitor();
		TargetVirtualMachineRepresentation.getInstance().getVirtualMachine().resume();
		try {
		while (DebuggerContext.context().isRunning()) {
			TargetApplicationRepresentation.getInstance().takeSnapshotOfTargetApplication(
					TargetVirtualMachineRepresentation.getInstance().getVirtualMachine(), null);
			TargetApplicationBreakpointRepresentation.getInstance().refreshBreakpoints();

			EventSet eventSet = null;
			try {
				eventSet = TargetVirtualMachineRepresentation.getInstance().getVirtualMachine().eventQueue().remove();
			} catch (InterruptedException ignored) {
			} catch (com.sun.jdi.VMDisconnectedException e) {
				SimpleDebuggerLogger.info("VM disconnected, exiting debug loop.");
				break;
			}

			if (Objects.isNull(eventSet))
				continue;

			for (Event event : eventSet) {
				if (DebuggerContext.context().getStatus().equals(SimpleDebuggerStatus.DEBUGGER_STOPPED))
					break;
				if (event instanceof ClassPrepareEvent classPrepareEvent) {
					TargetApplicationBreakpointRepresentation.getInstance()
							.onClassPrepared(classPrepareEvent.referenceType());
					TargetApplicationBreakpointRepresentation.getInstance().refreshBreakpoints();
				} else if (event instanceof BreakpointEvent) {
					DebugSession debugSession = new DebugSessionImpl(event);
					Thread sessionThread = new Thread(debugSession);
					sessionThread.setDaemon(true);
					sessionThread.start();
					try {
						sessionThread.join();
					} catch (InterruptedException ignored) {
					}
				}
			}
			eventSet.resume();
		}
		} catch (com.sun.jdi.VMDisconnectedException e) {
		    SimpleDebuggerLogger.info("Target application terminated. Debugger disconnected.");
		} finally {
			SimpleDebuggerEventCollector.instance().collectDebugEvent(new DebugEvent<SimpleDebuggerEventType>(SimpleDebuggerEventType.USER_CLOSED_INSPECTION_SEANCE, null));
			SimpleDebuggerEventCollector.instance().collectDebugEvent(new DebugEvent<SimpleDebuggerEventType>(SimpleDebuggerEventType.USER_CLOSED_DEBUG_WINDOW, null));
			DebuggerContext.context().setStatus(SimpleDebuggerStatus.DEBUGGER_STOPPED);
		}
	}
	
	private void startBreakpointMonitor() {
	    Thread breakpointMonitor = new Thread(() -> {
	        while (DebuggerContext.context().isRunning()) {
	            TargetApplicationBreakpointRepresentation.getInstance()
	                    .refreshPendingBreakpoints();

	            try {
	                Thread.sleep(500);
	            } catch (InterruptedException e) {
	                Thread.currentThread().interrupt();
	                break;
	            }
	        }
	    });

	    breakpointMonitor.setName("Breakpoint Monitor");
	    breakpointMonitor.setDaemon(true);
	    breakpointMonitor.start();
	}

	private void prepareDebug(EventQueue queue, String mainClassName) {
		SimpleDebuggerLogger.info("Debug preparation...");
		DebuggerContext.context().setStatus(SimpleDebuggerStatus.DEBUG_SESSION_PREPARING);
		SimpleDebugerWindowsManager.instance().getOrCreateMainWindow();
		EventRequestManager eventRequestManager = TargetVirtualMachineRepresentation.getInstance().getVirtualMachine()
				.eventRequestManager();
		ClassPrepareRequest classPrepareRequest = eventRequestManager.createClassPrepareRequest();
		classPrepareRequest.addClassFilter(mainClassName);
		classPrepareRequest.enable();

		boolean preparing = true;
		while (preparing) {
			EventSet eventSet = null;
			try {
				eventSet = queue.remove();
			} catch (InterruptedException ignored) {
			}

			if (Objects.nonNull(eventSet)) {
				for (Event event : eventSet) {
					if (event instanceof VMStartEvent) {
						SimpleDebuggerLogger.info("VMStartEvent received");
					} else if (event instanceof ClassPrepareEvent classPrepareEvent) {
						SimpleDebuggerLogger.info("ClassPrepareEvent received");
						ReferenceType referenceType = classPrepareEvent.referenceType();
						Method mainMethod = referenceType.methodsByName("main").get(0);
						Location firstLine = null;
						try {
							firstLine = mainMethod.allLineLocations().get(0);
						} catch (AbsentInformationException ignored) {
						}

						BreakpointRequest breakpointRequest = eventRequestManager.createBreakpointRequest(firstLine);
						breakpointRequest.enable();
						try {
							SimpleDebuggerLogger
									.info("Breakpoint set at " + firstLine.sourceName() + ":" + firstLine.lineNumber());
							preparing = false;
							break;
						} catch (AbsentInformationException ignored) {
						}
					}
					eventSet.resume();
				}
			}
			SimpleDebuggerLogger.info("Debug preparation complete");
			DebuggerContext.context().setStatus(SimpleDebuggerStatus.DEBUG_SESSION_PREPARED);
		}
	}

	/** Factory for creating a debug workflow asynchronously */
	public static class SimpleDebuggerWorkFlowFactory {

		public static void createWorkflow(DebugConfiguration debugConfiguration,
				OnWorkflowReadyListener onWorkflowReadyListener) {
			SimpleDebuggerLogger.info("Starting debug workflow");

			CompletableFuture.runAsync(() -> {
				if (isDebugPortBusy(debugConfiguration.getPort())) {
					DebuggerContext.context().setStatus(SimpleDebuggerStatus.DEBUGGER_WILL_NOT_START);
					SimpleDebuggerLogger.warn("Debug port " + debugConfiguration.getPort() + " is already in use");
					notifyAlreadyRunning(debugConfiguration);
					return;
				}
				DebuggerContext.context().setStatus(SimpleDebuggerStatus.DEBUGGER_STARTING);
				VirtualMachine virtualMachine = launchVirtualMachine(debugConfiguration);
				IBreakpointManager breakpointManager = waitForBreakpointManager();
				TargetApplicationBreakpointRepresentation.getInstanceFor(breakpointManager);
				BreakePointListener breakpointListener = new BreakePointListener();
				breakpointManager.setEnabled(true);
				breakpointManager.addBreakpointListener(breakpointListener);
				TargetVirtualMachineRepresentation.getInstanceFor("localhost", debugConfiguration.getPort(),
						virtualMachine);
				if (Objects.nonNull(onWorkflowReadyListener)) {
					Display.getDefault().asyncExec(() -> onWorkflowReadyListener.onReady(
							new SimpleDebuggerWorkFlow(breakpointManager, breakpointListener, debugConfiguration)));
				}
				SimpleDebuggerLogger.info("VM launched: " + virtualMachine.description());
			});
		}

		private static boolean isDebugPortBusy(int port) {
			try (Socket socket = new java.net.Socket("localhost", port)) {
				return true;
			} catch (IOException e) {
				return false;
			}
		}

		private static void notifyAlreadyRunning(DebugConfiguration debugConfiguration) {
			Display.getDefault().asyncExec(() -> {
				Shell shell = Display.getDefault().getActiveShell();
				MessageDialog.openError(shell, "Debug session already running",
						"Application is already running on port " + debugConfiguration.getPort());
			});
		}

		private static IBreakpointManager waitForBreakpointManager() {
			CompletableFuture<IBreakpointManager> future = new CompletableFuture<>();
			Runnable check = new Runnable() {
				@Override
				public void run() {
					DebugPlugin plugin = DebugPlugin.getDefault();
					if (Objects.nonNull(plugin) && Objects.nonNull(plugin.getBreakpointManager())) {
						future.complete(plugin.getBreakpointManager());
					} else {
						Display.getDefault().timerExec(500, this);
					}
				}
			};
			Display.getDefault().asyncExec(check);
			return future.join();
		}

		private static VirtualMachine launchVirtualMachine(DebugConfiguration debugConfiguration) {
			VirtualMachine virtualMachine = null;
			DebuggerContext.context().setStatus(SimpleDebuggerStatus.VM_AWAITING_CONNECTION);
			try {
				LaunchingConnector connector = Bootstrap.virtualMachineManager().defaultConnector();
				Map<String, Connector.Argument> launchArguments = connector.defaultArguments();
				launchArguments.get("main").setValue(debugConfiguration.getMainClassName());
				String options = "-cp " + debugConfiguration.getOutputFolder() + " "
						+ debugConfiguration.getvirtualMachineOptionsStringWithoutJDWP();
				launchArguments.get("options").setValue(options);
				launchArguments.get("suspend").setValue("true");
				virtualMachine = connector.launch(launchArguments);
				SimpleDebuggerLogger.info("==> VM LAUNCHED (SUSPENDED): " + virtualMachine.description());
				attachConsoleWriters(virtualMachine.process());
				DebuggerContext.context().setStatus(SimpleDebuggerStatus.VM_CONNECTED);
				return virtualMachine;
			} catch (Exception ex) {
				SimpleDebuggerLogger.error("Cannot launch VM", ex);
				Display.getDefault().asyncExec(() -> {
					MainWindow debugWindow = SimpleDebugerWindowsManager.instance().getOrCreateMainWindow();
					debugWindow.showError("Cannot launch VM", ex.getMessage());
				});

			}
			return virtualMachine;
		}

		private static void attachConsoleWriters(Process process) {
			new Thread(new ConsoleWriter(process.getInputStream(), "[TARGET]")).start();
			new Thread(new ConsoleWriter(process.getErrorStream(), "[TARGET-ERR]")).start();
		}
	}
}
