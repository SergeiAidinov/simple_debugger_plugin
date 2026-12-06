package com.gmail.aydinov.sergey.simple_debugger_plugin.abstraction;

import com.sun.jdi.VirtualMachine;
import java.util.Objects;

/**
 * Singleton representation of a target virtual machine.
 * The instance is created only once and cannot be recreated.
 */
public class TargetVirtualMachineRepresentation {
	private static TargetVirtualMachineRepresentation instance;
	private final String host;
	private final Integer port;
	private final VirtualMachine virtualMachine;

	/** 
	 * Private constructor — use getInstanceFor(...) to create the instance. 
	 */
	private TargetVirtualMachineRepresentation(String host, Integer port, VirtualMachine virtualMachine) {
		Objects.requireNonNull(virtualMachine, "VirtualMachine must not be null");
		this.host = host;
		this.port = port;
		this.virtualMachine = virtualMachine;
	}

	/**
	 * Creates and returns an instance with the specified parameters.
	 * Throws an exception if an instance already exists.
	 */
	public static synchronized TargetVirtualMachineRepresentation getInstanceFor(String host, Integer port,
			VirtualMachine virtualMachine) {
		if (instance != null) {
			throw new IllegalStateException("TargetVirtualMachineRepresentation has already been created!");
		}
		instance = new TargetVirtualMachineRepresentation(host, port, virtualMachine);
		return instance;
	}

	/**
	 * Returns the previously created instance.
	 * Throws an exception if the instance has not yet been created.
	 */
	public static TargetVirtualMachineRepresentation getInstance() {
		if (instance == null) {
			throw new IllegalStateException(
					"TargetVirtualMachineRepresentation has not been created yet. Call getInstanceFor(...) first!");
		}
		return instance;
	}

	public String getHost() {
		return host;
	}

	public Integer getPort() {
		return port;
	}

	public VirtualMachine getVirtualMachine() {
		return virtualMachine;
	}
}