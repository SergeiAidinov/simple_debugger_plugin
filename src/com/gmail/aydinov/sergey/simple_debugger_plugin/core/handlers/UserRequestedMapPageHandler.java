package com.gmail.aydinov.sergey.simple_debugger_plugin.core.handlers;

import java.util.Objects;
import java.util.Optional;

import com.gmail.aydinov.sergey.simple_debugger_plugin.abstraction.UniversalElementRepresentation;
import com.gmail.aydinov.sergey.simple_debugger_plugin.abstraction.data_model.TargetApplicationRepresentation;
import com.gmail.aydinov.sergey.simple_debugger_plugin.core.DebuggerContext;
import com.gmail.aydinov.sergey.simple_debugger_plugin.core.data_provider.MapDataProvider;
import com.gmail.aydinov.sergey.simple_debugger_plugin.core.inspection.PageableDataProviderHolderImpl;
import com.gmail.aydinov.sergey.simple_debugger_plugin.core.inspection.HandlerContext;
import com.gmail.aydinov.sergey.simple_debugger_plugin.core.inspection.InspectionHandlerContext;
import com.gmail.aydinov.sergey.simple_debugger_plugin.core.interfaces.UIEventHandler;
import com.gmail.aydinov.sergey.simple_debugger_plugin.core.interfaces.holder.DataProviderHolder;
import com.gmail.aydinov.sergey.simple_debugger_plugin.core.interfaces.provider.PageableDataProvider;
import com.gmail.aydinov.sergey.simple_debugger_plugin.dto.PairDTO;
import com.gmail.aydinov.sergey.simple_debugger_plugin.dto.ui_dto.InnerElementRepresentationDTO;
import com.gmail.aydinov.sergey.simple_debugger_plugin.event.ui_event.AbstractUIEvent;
import com.gmail.aydinov.sergey.simple_debugger_plugin.event.ui_event.UIEvent;
import com.sun.jdi.ObjectReference;

public class UserRequestedMapPageHandler implements UIEventHandler {
	@SuppressWarnings("unchecked")
	@Override
	public boolean handle(HandlerContext abstractUIEventContext, AbstractUIEvent abstractSimpleDebuggerUIEvent) {
		if (DebuggerContext.context().isInspectionSeanceActive() == false)
			return true;
		InspectionHandlerContext inspectionHandlerContext = (InspectionHandlerContext) abstractUIEventContext;
		UIEvent<PairDTO<InnerElementRepresentationDTO, Integer>> userReqeustedMapPageEvent = null;
		try {
			userReqeustedMapPageEvent = (UIEvent<PairDTO<InnerElementRepresentationDTO, Integer>>) abstractSimpleDebuggerUIEvent;
		} catch (ClassCastException castException) {
			System.out.println(castException);
		}
		final long id = userReqeustedMapPageEvent.getPayload().getFirst().getObjectId();
		String descriprion = userReqeustedMapPageEvent.getPayload().getFirst().getElementName() + " page: "
				+ userReqeustedMapPageEvent.getPayload().getSecond();
		System.out.println(descriprion);
		inspectionHandlerContext.getInspectionSeanceCache().addOrModifyBreadCrumb(
				userReqeustedMapPageEvent.getPayload().getFirst().getObjectId(), userReqeustedMapPageEvent, descriprion,
				userReqeustedMapPageEvent.getPayload().getSecond());
		DataProviderHolder dataProviderHolder = inspectionHandlerContext.getInspectionSeanceCache()
				.getDataProviderHolders().get(id);
		if (Objects.nonNull(dataProviderHolder)) {
			dataProviderHolder.handleEvent(userReqeustedMapPageEvent);
			System.out.println();
		} else {
			Optional<UniversalElementRepresentation> i = TargetApplicationRepresentation.getInstance().getAllElements()
					.stream().filter(e -> e instanceof UniversalElementRepresentation)
					.map(e -> (UniversalElementRepresentation) e)
					.filter(e -> Objects.equals(e.getObjectReferenceId(), id)).findAny();
			UniversalElementRepresentation mapRepresentation;
			if (i.isPresent()) {
				mapRepresentation = i.get();
			} else {
				ObjectReference objectReference = inspectionHandlerContext.getInspectionSeanceCache().getLoadedPieces()
						.get(id);
				if (objectReference == null) {
					System.err.println("Map object not found in inspection cache. ID: " + id);
					return false;
				}
				InnerElementRepresentationDTO requestedMap = userReqeustedMapPageEvent.getPayload().getFirst();
				mapRepresentation = UniversalElementRepresentation.fromObjectReference(objectReference,
						requestedMap.getElementName(), requestedMap.getAdditionalInfo(), requestedMap.getElementType(),
						requestedMap.getValueCategory(), requestedMap.getTypeOrReturnType(),
						requestedMap.getObjectId());
			}
			PageableDataProvider mapDataProvider = new MapDataProvider(mapRepresentation, inspectionHandlerContext);
			dataProviderHolder = new PageableDataProviderHolderImpl(mapDataProvider,
					DebuggerContext.context().getInspectionSeanceId());
			dataProviderHolder.startDataProvider();
			inspectionHandlerContext.getInspectionSeanceCache().getDataProviderHolders().put(id, dataProviderHolder);
			System.out.println(userReqeustedMapPageEvent);
			inspectionHandlerContext.getInspectionSeanceCache().getDataProviderHolders().get(id)
					.handleEvent(userReqeustedMapPageEvent);
		}
		return false;
	}
}
