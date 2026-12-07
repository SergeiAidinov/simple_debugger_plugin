package com.gmail.aydinov.sergey.simple_debugger_plugin.core.data_provider;

import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import com.gmail.aydinov.sergey.simple_debugger_plugin.abstraction.UniversalElementRepresentation;
import com.gmail.aydinov.sergey.simple_debugger_plugin.abstraction.UniversalElementRepresentation.ValueCategory;
import com.gmail.aydinov.sergey.simple_debugger_plugin.core.inspection.InspectionHandlerContext;
import com.gmail.aydinov.sergey.simple_debugger_plugin.core.interfaces.provider.DataProvider;
import com.gmail.aydinov.sergey.simple_debugger_plugin.core.interfaces.provider.TerminableDataProvider;
import com.gmail.aydinov.sergey.simple_debugger_plugin.dto.PairDTO;
import com.gmail.aydinov.sergey.simple_debugger_plugin.dto.TripletDTO;
import com.gmail.aydinov.sergey.simple_debugger_plugin.dto.ui_dto.BreadCrumbDTO;
import com.gmail.aydinov.sergey.simple_debugger_plugin.dto.ui_dto.InnerElementRepresentationDTO;
import com.gmail.aydinov.sergey.simple_debugger_plugin.dto.ui_dto.MapEntryDTO;
import com.gmail.aydinov.sergey.simple_debugger_plugin.dto.ui_dto.inspection.MapPageDTO;
import com.gmail.aydinov.sergey.simple_debugger_plugin.event.SimpleDebuggerEventTypes;
import com.gmail.aydinov.sergey.simple_debugger_plugin.event.SimpleDebuggerEventTypes.SimpleDebuggerEventType;
import com.gmail.aydinov.sergey.simple_debugger_plugin.event.collectors.DebugEventCollector;
import com.gmail.aydinov.sergey.simple_debugger_plugin.event.collectors.SimpleDebuggerEventCollector;
import com.gmail.aydinov.sergey.simple_debugger_plugin.event.debug_event.DebugEvent;
import com.gmail.aydinov.sergey.simple_debugger_plugin.utils.DebugUtils;
import com.sun.jdi.BooleanValue;
import com.sun.jdi.ClassNotLoadedException;
import com.sun.jdi.ClassType;
import com.sun.jdi.Field;
import com.sun.jdi.IncompatibleThreadStateException;
import com.sun.jdi.InvalidTypeException;
import com.sun.jdi.InvocationException;
import com.sun.jdi.Method;
import com.sun.jdi.ObjectReference;
import com.sun.jdi.ReferenceType;
import com.sun.jdi.ThreadReference;
import com.sun.jdi.Value;

public final class MapDataProvider implements TerminableDataProvider {
	private final UniversalElementRepresentation mapRepresentation;
	private final InspectionHandlerContext inspectionHandlerContext;
	private final NavigableMap<Integer, Map.Entry<Value, Value>> mapElements = new ConcurrentSkipListMap<>();
	private final DebugEventCollector debugEventCollector = SimpleDebuggerEventCollector.instance();
	private final AtomicInteger order = new AtomicInteger(0);
	private ThreadReference thread = null;
	private ObjectReference iterator;
	private Method hasNextMethod = null;
	private Method nextMethod = null;
	private Method getMethod = null;
	private ClassType iteratorType = null;
	private Integer pageNumber = null;
	private volatile String totalPages = "calculating...";
	private volatile String totalEntries = "calculating...";
	private InitializationState initState = InitializationState.NOT_STARTED;
	private final AtomicBoolean allElementsLoaded = new AtomicBoolean(false);
	private final AtomicBoolean readingInProgress = new AtomicBoolean(false);
	private final AtomicBoolean currentRequestActive = new AtomicBoolean(true);
	private long dataProviderHolderId;

	public MapDataProvider(long id, UniversalElementRepresentation mapRepresentation, InspectionHandlerContext inspectionHandlerContext) {
		dataProviderHolderId = id;
		this.mapRepresentation = mapRepresentation;
		this.inspectionHandlerContext = inspectionHandlerContext;
	}

	private enum InitializationState {
		NOT_STARTED, IN_PROGRESS, SUCCESS, FAILED
	}

	@Override
	public void handlePageRequest(Integer pageNumber) {
		System.out.println(
		        "MapDataProvider: page request. Holder ID: " + dataProviderHolderId
		                + ", requested page: " + pageNumber
		                + ", loaded elements: " + mapElements.size()
		                + ", next index: " + order.get()
		                + ", all elements loaded: " + allElementsLoaded.get());
		if (Objects.isNull(pageNumber))
			this.pageNumber = 0;
		else
			this.pageNumber = pageNumber;
		currentRequestActive.set(true);
		DataProvider.jdiAccessLock.lock();
		try {
			if (initState == InitializationState.NOT_STARTED) {
				initState = InitializationState.IN_PROGRESS;
				if (initiate())
					initState = InitializationState.SUCCESS;
				else
					initState = InitializationState.FAILED;
			}
		} finally {
			DataProvider.jdiAccessLock.unlock();
		}
		DataProvider.jdiAccessLock.lock();
		try {
			if (readingInProgress.compareAndSet(false, true))
				iterateThroughMap();
		} finally {
			DataProvider.jdiAccessLock.unlock();
		}
		
		NavigableMap<Integer, Entry<Value, Value>> selectedItems = waitForPageLoading();
		if (!currentRequestActive.get())
		    return;
		MapPageDTO<InnerElementRepresentationDTO, InnerElementRepresentationDTO> page = createPageOfMap(
				mapRepresentation, selectedItems);
		List<PairDTO<Integer, BreadCrumbDTO>> breadCrumbs = inspectionHandlerContext.getInspectionSeanceCache()
				.groupBreadCrumbsintoPairs();
		page.setBreadcrumbs(breadCrumbs);
		debugEventCollector.collectDebugEvent(new DebugEvent<>(
				SimpleDebuggerEventTypes.SimpleDebuggerEventType.DISPLAY_PAGE_OF_INSPECTABLE_MAP, page));
		debugEventCollector.collectDebugEvent(
				new DebugEvent<>(SimpleDebuggerEventTypes.SimpleDebuggerEventType.CLOSE_LOADING_POPUP, null));
	}

	private void iterateThroughMap() {
		System.out.println(
		        "MapDataProvider: iteration started. Holder ID: " + dataProviderHolderId
		                + ", next index: " + order.get());
		if (allElementsLoaded.get())
			return;
		new Thread(() -> {
			try {
				while (currentRequestActive.get()) {
					DataProvider.jdiAccessLock.lock();
					try {
						final Value hasNextVal = iterator.invokeMethod(thread, hasNextMethod, Collections.emptyList(),
								ObjectReference.INVOKE_SINGLE_THREADED);
						if (!(hasNextVal instanceof BooleanValue bv))
							break;
						if (!bv.value()) {
							allElementsLoaded.set(true);
							break;
						}
						final Value key = iterator.invokeMethod(thread, nextMethod, Collections.emptyList(),
								ObjectReference.INVOKE_SINGLE_THREADED);
						final Value value = mapRepresentation.getObjectReference().invokeMethod(thread, getMethod,
								List.of(key), ObjectReference.INVOKE_SINGLE_THREADED);
						if (key instanceof ObjectReference keyObjectReference)
							inspectionHandlerContext.getInspectionSeanceCache().getLoadedPieces()
									.put(keyObjectReference.uniqueID(), keyObjectReference);
						if (value instanceof ObjectReference valueObjectReference)
							inspectionHandlerContext.getInspectionSeanceCache().getLoadedPieces()
									.put(valueObjectReference.uniqueID(), valueObjectReference);
						final int index = order.getAndIncrement();
						mapElements.put(index, new AbstractMap.SimpleEntry<>(key, value));
						if (index % 1000 == 0)
						    System.out.println("MapDataProvider: loaded element index: " + index);
					} catch (Exception e) {
						break;
					} finally {
						DataProvider.jdiAccessLock.unlock();
					}
				}
				if (allElementsLoaded.get()) {
					totalEntries = String.valueOf(mapElements.size());
					final int total = Integer.parseInt(totalEntries);
					final int pages = (total + DebugUtils.PAGE_SIZE - 1) / DebugUtils.PAGE_SIZE;
					totalPages = String.valueOf(pages);
				}
			} finally {
				readingInProgress.set(false);
				System.out.println(
			            "MapDataProvider: loading thread terminated. Holder ID: " + dataProviderHolderId
			                    + ", loaded elements: " + mapElements.size()
			                    + ", all elements loaded: " + allElementsLoaded.get()
			    );
			}
		}).start();
	}

	private boolean initiate() {
		ReferenceType refType = mapRepresentation.getObjectReference().referenceType();
		if (!(refType instanceof ClassType classType))
			return false;
		boolean isMap = classType.allInterfaces().stream().anyMatch(iface -> "java.util.Map".equals(iface.name()));
		if (!isMap)
			return false;
		Method getMethod = classType.concreteMethodByName("get", "(Ljava/lang/Object;)Ljava/lang/Object;");
		if (getMethod == null)
			return false;
		this.getMethod = getMethod;
		thread = inspectionHandlerContext.getBreakpointEvent().thread();
		Method keySetMethod = classType.concreteMethodByName("keySet", "()Ljava/util/Set;");
		if (keySetMethod == null)
			return false;
		Value keySetValue = null;
		try {
			keySetValue = mapRepresentation.getObjectReference().invokeMethod(thread, keySetMethod,
					Collections.emptyList(), ObjectReference.INVOKE_SINGLE_THREADED);
		} catch (InvalidTypeException | ClassNotLoadedException | IncompatibleThreadStateException
				| InvocationException e) {
			e.printStackTrace();
		}
		if (!(keySetValue instanceof ObjectReference keySetRef))
			return false;
		ReferenceType keySetType = keySetRef.referenceType();
		if (!(keySetType instanceof ClassType keySetClass))
			return false;
		Method iteratorMethod = keySetClass.concreteMethodByName("iterator", "()Ljava/util/Iterator;");
		if (iteratorMethod == null)
			return false;
		Value iteratorValue = null;
		try {
			iteratorValue = keySetRef.invokeMethod(thread, iteratorMethod, Collections.emptyList(),
					ObjectReference.INVOKE_SINGLE_THREADED);
		} catch (InvalidTypeException | ClassNotLoadedException | IncompatibleThreadStateException
				| InvocationException e) {
			e.printStackTrace();
		}
		if (!(iteratorValue instanceof ObjectReference iterator))
			return false;
		this.iterator = iterator;
		iteratorType = (ClassType) this.iterator.referenceType();
		hasNextMethod = iteratorType.concreteMethodByName("hasNext", "()Z");
		nextMethod = iteratorType.concreteMethodByName("next", "()Ljava/lang/Object;");
		if (hasNextMethod == null || nextMethod == null)
			return false;
		return true;
	}

	private MapPageDTO<InnerElementRepresentationDTO, InnerElementRepresentationDTO> createPageOfMap(
			UniversalElementRepresentation mapRepresentation,
			NavigableMap<Integer, Entry<Value, Value>> selectedItems) {
		List<Integer> sortedIndexes = selectedItems.keySet().stream().sorted().toList();
		Map<MapEntryDTO, MapEntryDTO> collectionElements = new LinkedHashMap<>();
		for (Integer order : sortedIndexes) {
			Value keyValue = selectedItems.get(order).getKey();
			Value valueValue = selectedItems.get(order).getValue();
			if ((keyValue instanceof ObjectReference keyReference)
					&& (valueValue instanceof ObjectReference valueReference)) {
				List<UniversalElementRepresentation> keySubordinates = populateSubordinatesElements(keyReference);
				List<UniversalElementRepresentation> valueSubordinates = populateSubordinatesElements(valueReference);
				List<InnerElementRepresentationDTO> keyEntries = keySubordinates.stream()
						.map(e -> InnerElementRepresentationDTO.InnerElementRepresentationDTOFactory.fromElement(e))
						.toList();
				List<InnerElementRepresentationDTO> valueEntries = valueSubordinates.stream()
						.map(e -> InnerElementRepresentationDTO.InnerElementRepresentationDTOFactory.fromElement(e))
						.toList();
				String keyValueText = DebugUtils.getObjectReferenceValueAsString(keyReference) + " ("
						+ keyReference.type().name() + ", id=" + keyReference.uniqueID() + ")";
				ValueCategory keyCategory = DebugUtils.determineValueCategory(keyValue);
				ValueCategory valueCategory = DebugUtils.determineValueCategory(valueValue);
				String valueValueText = DebugUtils.getObjectReferenceValueAsString(valueReference) + " (id="
						+ valueReference.uniqueID() + ")";
				collectionElements.put(
						new MapEntryDTO(null, keyValueText, keyReference.uniqueID(), keyCategory, keyEntries,
								keyReference.type().name()),
						new MapEntryDTO(DebugUtils.getObjectReferenceValueAsString(keyReference), valueValueText,
								valueReference.uniqueID(), valueCategory, valueEntries, valueReference.type().name()));
			}
		}
		int fromIndex = pageNumber * DebugUtils.PAGE_SIZE;
		final int mapSize = mapElements.size();
		int toIndex = (mapSize >= fromIndex + DebugUtils.PAGE_SIZE) ? (fromIndex + DebugUtils.PAGE_SIZE - 1)
				: mapSize - 1;
		InnerElementRepresentationDTO mapRepresentationDto = InnerElementRepresentationDTO.InnerElementRepresentationDTOFactory
				.fromElement(mapRepresentation);
		MapPageDTO<InnerElementRepresentationDTO, InnerElementRepresentationDTO> page = MapPageDTO
				.<InnerElementRepresentationDTO, InnerElementRepresentationDTO>builder().anchorMap(mapRepresentationDto)
				.objectId(mapRepresentation.getObjectReferenceId()).elementName(mapRepresentation.getElementName())
				.elementType(mapRepresentation.getAdditionalInfo()).totalEntries(totalEntries).currentPage(pageNumber)
				.totalPages(totalPages).fromIndex(fromIndex).toIndex(toIndex).entries(collectionElements)
				.anchorTag(mapRepresentation.getTag()).build();
		return page;
	}

	private NavigableMap<Integer, Entry<Value, Value>> waitForPageLoading() {
		if (Objects.isNull(pageNumber))
			pageNumber = 0;
		NavigableMap<Integer, Entry<Value, Value>> selectedItems = Collections.emptyNavigableMap();
		int lastSentPageNumber = -1;
		while (currentRequestActive.get()) {
			selectedItems = mapElements.subMap(pageNumber * DebugUtils.PAGE_SIZE, true,
					pageNumber * DebugUtils.PAGE_SIZE + DebugUtils.PAGE_SIZE, false);
			if (selectedItems.size() == DebugUtils.PAGE_SIZE)
				return selectedItems;
			if (allElementsLoaded.get())
				return selectedItems;
			try {
				Thread.sleep(250);
			} catch (InterruptedException ignored) {
				Thread.currentThread().interrupt();
			    break;
			}
			if (((mapElements.size() / DebugUtils.PAGE_SIZE) > lastSentPageNumber)
					&& ((mapElements.size() / DebugUtils.PAGE_SIZE) < pageNumber)) {
				debugEventCollector.collectDebugEvent(new DebugEvent<>(
				        SimpleDebuggerEventType.SHOW_LOADING_POPUP,
				        TripletDTO.of(
				                "Loading page: " + (mapElements.size() / DebugUtils.PAGE_SIZE),
				                mapElements.size() / DebugUtils.PAGE_SIZE,
				                dataProviderHolderId)));
				lastSentPageNumber = mapElements.size() / DebugUtils.PAGE_SIZE;
			}
		}
		return selectedItems;
	}

	public List<UniversalElementRepresentation> populateSubordinatesElements(ObjectReference objRef) {
		if (objRef == null)
			return Collections.emptyList();
		List<UniversalElementRepresentation> subordinates = new ArrayList<>();
		DataProvider.jdiAccessLock.lock();
		try {
			ReferenceType refType = objRef.referenceType();
			for (Method method : refType.allMethods()) {
				if (DebugUtils.shouldSkipMethod(method))
					continue;
				List<String> args = method.argumentTypeNames();
				String methodArgs = String.join(", ", args);
				subordinates.add(UniversalElementRepresentation.builder().referenceType(refType).objectReference(objRef)
						.elementName(method.name() + "()").additionalInfo(method.returnTypeName())
						.elementType(UniversalElementRepresentation.UniversalElementType.METHOD)
						.currentRole(UniversalElementRepresentation.CurrentRole.INNER)
						.value(refType.name() + "." + method.name() + "(" + methodArgs + ")")
						.isStatic(method.isStatic())
						.valueCategory(UniversalElementRepresentation.ValueCategory.NOT_SPECIFIED)
						.typeOrReturnType(method.returnTypeName()).uniqueId(UUID.randomUUID()).parentUniqueId(null)
						.level(-1).build());
			}
			for (Field field : refType.allFields()) {
				Value value = getFieldValue(field, objRef);
				String valueText = DebugUtils.getLocalVariableValueAsString(value);
				subordinates.add(UniversalElementRepresentation.builder().referenceType(refType).objectReference(objRef)
						.elementName(field.name()).additionalInfo(field.typeName())
						.elementType(UniversalElementRepresentation.UniversalElementType.FIELD)
						.currentRole(UniversalElementRepresentation.CurrentRole.INNER).value(valueText)
						.isStatic(field.isStatic()).valueCategory(DebugUtils.determineValueCategory(value))
						.typeOrReturnType(field.typeName()).uniqueId(UUID.randomUUID()).parentUniqueId(null).level(-1)
						.build());
			}
		} finally {
			DataProvider.jdiAccessLock.unlock();
		}
		return subordinates;
	}

	private Value getFieldValue(Field field, ObjectReference instance) {
		try {
			if (field.isStatic()) {
				return field.declaringType().getValue(field);
			}
			if (instance != null) {
				return instance.getValue(field);
			}
			return null;
		} catch (Exception e) {
			return null;
		}
	}

	@Override
	public void terminateCurrentRequest() {
		 System.out.println(
		            "MapDataProvider: cancellation requested. Holder ID: " + dataProviderHolderId
		    );
		currentRequestActive.set(false);
	}

	@Override
	public long getDataProviderHolderId() {
		return dataProviderHolderId;
	}
}