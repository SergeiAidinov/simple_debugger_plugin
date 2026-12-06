package com.gmail.aydinov.sergey.simple_debugger_plugin.event;

import java.util.EnumSet;

import com.gmail.aydinov.sergey.simple_debugger_plugin.core.handlers.EmptyHandler;
import com.gmail.aydinov.sergey.simple_debugger_plugin.core.handlers.IgnoreEverntHandler;
import com.gmail.aydinov.sergey.simple_debugger_plugin.core.handlers.UserCancelledLoading;
import com.gmail.aydinov.sergey.simple_debugger_plugin.core.handlers.UserChangedFieldHandler;
import com.gmail.aydinov.sergey.simple_debugger_plugin.core.handlers.UserChangedVariableHandler;
import com.gmail.aydinov.sergey.simple_debugger_plugin.core.handlers.UserClickedBreadcrumbHandler;
import com.gmail.aydinov.sergey.simple_debugger_plugin.core.handlers.UserClosedDebugWindowHandler;
import com.gmail.aydinov.sergey.simple_debugger_plugin.core.handlers.UserObjectExamHandler;
import com.gmail.aydinov.sergey.simple_debugger_plugin.core.handlers.UserObjectInspectionSeanceHandler;
import com.gmail.aydinov.sergey.simple_debugger_plugin.core.handlers.UserRequestedAdditionalInfoAboutCollectionHandler;
import com.gmail.aydinov.sergey.simple_debugger_plugin.core.handlers.UserRequestedAdditionalInfoAboutObjectInInspectionSeanceHandler;
import com.gmail.aydinov.sergey.simple_debugger_plugin.core.handlers.UserRequestedCollectionPageHandler;
import com.gmail.aydinov.sergey.simple_debugger_plugin.core.handlers.UserRequestedMapPageHandler;
import com.gmail.aydinov.sergey.simple_debugger_plugin.core.handlers.UserRerquestedAdditionalInfoAboutObjectHandler;
import com.gmail.aydinov.sergey.simple_debugger_plugin.core.interfaces.UIEventHandler;
import com.gmail.aydinov.sergey.simple_debugger_plugin.dto.PairDTO;
import com.gmail.aydinov.sergey.simple_debugger_plugin.dto.TopLevelElementRepresentationDTO;
import com.gmail.aydinov.sergey.simple_debugger_plugin.dto.UserChangedFieldEventDTO;
import com.gmail.aydinov.sergey.simple_debugger_plugin.dto.UserChangedVariableEventDTO;
import com.gmail.aydinov.sergey.simple_debugger_plugin.dto.ui_dto.DebugWindowDataDTO;
import com.gmail.aydinov.sergey.simple_debugger_plugin.dto.ui_dto.InnerElementRepresentationDTO;
import com.gmail.aydinov.sergey.simple_debugger_plugin.dto.ui_dto.details.UserInstanceDetailsDTO;
import com.gmail.aydinov.sergey.simple_debugger_plugin.dto.ui_dto.inspection.ArrayPageDTO;
import com.gmail.aydinov.sergey.simple_debugger_plugin.dto.ui_dto.inspection.MapPageDTO;
import com.gmail.aydinov.sergey.simple_debugger_plugin.dto.ui_dto.inspection.UserObjectPageDTO;

/**
 * Types of events exchanged between the debugger and the user interface.
 *
 * Author: Sergei Aidinov Email: sergey.aydinov@gmail.com
 */
public final class SimpleDebuggerEventTypes {
	private SimpleDebuggerEventTypes() {
		// Utility class, prevent instantiation
	}

	/**
	 * Defines all event types exchanged between the debugger and the user
	 * interface.
	 */
	public enum SimpleDebuggerEventType {
		// ============= DEBUGGER EVENTS =============
		/** The target application stopped at a breakpoint. */
		STOPPED_AT_BREAKPOINT(DebugWindowDataDTO.class, null),
		/** A method was invoked in the target application. */
		METHOD_INVOKE(String.class, null),
		// ============= DEBUG WINDOW EVENTS =============
		/** Refreshes the debugger console. */
		REFRESH_CONSOLE(String.class, null),
		/** Updates the state of the resume button. */
		SET_RESUME_BUTTON_STATE(Boolean.class, new IgnoreEverntHandler()),
		/** Opens or closes the inspection window. */
		DISPLAY_INSPECTION_WINDOW(Boolean.class, null),
		/** The user requested resuming the target application. */
		USER_PRESSED_RESUME_BUTTON(Void.class, new EmptyHandler()),
		/** The user changed a field value. */
		USER_CHANGED_FIELD(UserChangedFieldEventDTO.class, new UserChangedFieldHandler()),
		/** The user changed a variable value. */
		USER_CHANGED_VARIABLE(UserChangedVariableEventDTO.class, new UserChangedVariableHandler()),
		/** The user closed the debug window. */
		USER_CLOSED_DEBUG_WINDOW(Void.class, new UserClosedDebugWindowHandler()),
		/**
		 * The user requested additional information about an object in the debug
		 * session.
		 */
		USER_REQUESTED_ADDITIONAL_INFO_ABOUT_OBJECT_IN_DEBUG_SESSION(InnerElementRepresentationDTO.class,
				new UserRerquestedAdditionalInfoAboutObjectHandler()),
		/** The user requested additional information about a collection. */
		USER_REQUESTED_ADDITIONAL_INFO_ABOUT_COLLECTION(InnerElementRepresentationDTO.class,
				new UserRequestedAdditionalInfoAboutCollectionHandler()),
		// ============= INSPECTION WINDOW USER EVENTS =============
		/** The user closed the current inspection session. */
		USER_CLOSED_INSPECTION_SEANCE(null, new IgnoreEverntHandler()),
		/** Updates the state of the collection inspection window. */
		SET_COLLECTION_INSPECT_WINDOW_STATE(Boolean.class, null),
		/** The user requested a page of an inspected collection. */
		USER_REQUESTED_COLLECTION_PAGE(PairDTO.class, new UserRequestedCollectionPageHandler()),
		/** The user requested a page of an inspected map. */
		USER_REQUESTED_MAP_PAGE(PairDTO.class, new UserRequestedMapPageHandler()),
		/**
		 * The user requested additional information about an object in an inspection
		 * session.
		 */
		USER_REQUESTED_ADDITIONAL_INFO_ABOUT_OBJECT_IN_INSPECTION_SEANCE(InnerElementRepresentationDTO.class,
				new UserRequestedAdditionalInfoAboutObjectInInspectionSeanceHandler()),
		/** The user started inspecting an object at a breakpoint. */
		USER_EXAMINES_USER_OBJECT_AT_BREAKPOINT(InnerElementRepresentationDTO.class, new UserObjectExamHandler()),
		/** The user started inspecting an object in a debug session. */
		USER_INSPECTS_USER_OBJECT_IN_DEBUG_SESSION(InnerElementRepresentationDTO.class,
				new UserObjectInspectionSeanceHandler()),
		/** The user started inspecting an object in an inspection session. */
		USER_INSPECTS_USER_OBJECT_IN_INSPECTION_SEANCE(InnerElementRepresentationDTO.class,
				new UserObjectInspectionSeanceHandler()),
		/** The user selected a breadcrumb in the inspection window. */
		USER_CLICKED_BREADCRUMB(PairDTO.class, new UserClickedBreadcrumbHandler()),
		/** The user cancelled a loading operation. */
		USER_CANCELLED_LOADING(Long.class, new UserCancelledLoading()),
		// ============= INSPECTION WINDOW DISPLAY EVENTS =============
		/** Displays the anchor element in the inspection window. */
		SHOW_ANCHOR_ELEMENT(TopLevelElementRepresentationDTO.class, null),
		/** Displays additional information about an object in an inspection session. */
		DISPLAY_ADDITIONAL_INFO_ABOUT_OBJECT_IN_INSPECTION_SEANCE(UserInstanceDetailsDTO.class, null),
		/** Displays a page of an inspected iterable. */
		DISPLAY_PAGE_OF_INSPECTABLE_ITERABLE(ArrayPageDTO.class, null),
		/** Displays a page of an inspected map. */
		DISPLAY_PAGE_OF_INSPECTABLE_MAP(MapPageDTO.class, null),
		/** Displays a page of an inspected user object. */
		DISPLAY_PAGE_OF_INSPECTABLE_USER_OBJECT(UserObjectPageDTO.class, null),
		/** Displays the loading popup. */
		SHOW_LOADING_POPUP(PairDTO.class, null),
		/** Closes the loading popup. */
		CLOSE_LOADING_POPUP(null, null);

		private final Class<?> payloadType;
		private final UIEventHandler uiEventHandler;

		SimpleDebuggerEventType(Class<?> payloadType, UIEventHandler uiEventHandler) {
			this.payloadType = payloadType;
			this.uiEventHandler = uiEventHandler;
		}

		public Class<?> getPayloadType() {
			return payloadType;
		}

		public UIEventHandler getUiEventHandler() {
			return uiEventHandler;
		}
	}
	// --- Event groups used for event routing ---

	private static final EnumSet<SimpleDebuggerEventType> INSPECTION_EVENTS = EnumSet.of(
			SimpleDebuggerEventType.SET_COLLECTION_INSPECT_WINDOW_STATE,
			SimpleDebuggerEventType.USER_REQUESTED_COLLECTION_PAGE, SimpleDebuggerEventType.USER_REQUESTED_MAP_PAGE,
			SimpleDebuggerEventType.USER_CLOSED_INSPECTION_SEANCE,
			SimpleDebuggerEventType.DISPLAY_ADDITIONAL_INFO_ABOUT_OBJECT_IN_INSPECTION_SEANCE,
			SimpleDebuggerEventType.DISPLAY_PAGE_OF_INSPECTABLE_ITERABLE,
			SimpleDebuggerEventType.DISPLAY_PAGE_OF_INSPECTABLE_MAP,
			SimpleDebuggerEventType.USER_REQUESTED_ADDITIONAL_INFO_ABOUT_OBJECT_IN_INSPECTION_SEANCE,
			SimpleDebuggerEventType.USER_INSPECTS_USER_OBJECT_IN_INSPECTION_SEANCE,
			SimpleDebuggerEventType.USER_CLICKED_BREADCRUMB, SimpleDebuggerEventType.SHOW_LOADING_POPUP,
			SimpleDebuggerEventType.CLOSE_LOADING_POPUP, SimpleDebuggerEventType.USER_CANCELLED_LOADING,
			SimpleDebuggerEventType.USER_EXAMINES_USER_OBJECT_AT_BREAKPOINT);

	public static boolean isInspectionEvent(SimpleDebuggerEventType type) {
		return INSPECTION_EVENTS.contains(type);
	}
}
