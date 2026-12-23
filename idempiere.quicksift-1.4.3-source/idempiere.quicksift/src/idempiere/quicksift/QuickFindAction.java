package idempiere.quicksift;

import java.util.logging.Level;
import java.util.logging.Logger;

import org.adempiere.webui.action.IAction;
import org.adempiere.webui.adwindow.ADWindow;
import org.adempiere.webui.adwindow.ADWindowContent;
import org.adempiere.webui.adwindow.IADTabbox;
import org.adempiere.webui.adwindow.IADTabpanel;
import org.compiere.model.GridTab;
import org.zkoss.zk.ui.util.Clients;
import org.zkoss.zul.Toolbarbutton;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * QuickSift "Quick Find" window toolbar button (AD_ToolBarButton.ActionClassName = this class name).
 * Opens a small dialog that filters the active tab.
 */
public class QuickFindAction implements IAction {

	private static final Logger log = Logger.getLogger(QuickFindAction.class.getName());
	public static final String ICON_SCLASS = "z-icon-QuickSift";

	static final String BUTTON_SCLASS = "qs-quickfind-btn";
	private static final Map<Toolbarbutton, Boolean> BUTTONS = Collections.synchronizedMap(new WeakHashMap<>());

	@Override
	public void execute(Object target) {
		try {
			if (!(target instanceof ADWindow)) return;
			ADWindowContent content = ((ADWindow) target).getADWindowContent();
			GridTab tab = content == null ? null : content.getActiveGridTab();
			IADTabpanel panel = activePanel((ADWindow) target);
			if (panel == null || tab == null) return;
			if (tab.needSave(true, true)) {
				Clients.showNotification("Save or undo your changes first.", "warning", null, "middle_center", 2500);
				return;
			}
			new QuickFindDialog(tab, panel).open();
		} catch (Throwable t) {
			log.log(Level.WARNING, "Quick Find failed", t);
			Clients.showNotification("Quick Find failed: " + t.getMessage(), "error", null, "middle_center", 3500);
		}
	}

	/** The tab panel of the active tab (header or the selected detail tab). */
	static IADTabpanel activePanel(ADWindow window) {
		if (window == null) return null;
		ADWindowContent content = window.getADWindowContent();
		if (content == null) return null;
		GridTab tab = content.getActiveGridTab();
		IADTabbox box = content.getADTab();
		if (tab == null || box == null) return null;
		IADTabpanel panel = box.getSelectedTabpanel();
		if (panel != null && panel.getGridTab() == tab) return panel;
		IADTabpanel detail = box.getSelectedDetailADTabpanel();
		if (detail != null && detail.getGridTab() == tab) return detail;
		return panel;
	}

	/** Shows the number of active filters on the Quick Find button of the panel's window. */
	static void updateBadge(IADTabpanel panel, int count) {
		ADWindow w = ADWindow.findADWindow(panel);
		if (w == null) return;
		List<Toolbarbutton> list;
		synchronized (BUTTONS) { list = new ArrayList<>(BUTTONS.keySet()); }
		for (Toolbarbutton b : list) {
			if (b.getDesktop() != panel.getDesktop() || ADWindow.findADWindow(b) != w) continue;
			String sc = b.getSclass() == null ? "" : b.getSclass();
			sc = sc.replaceAll("\\bqs-(active|n\\d)\\b", "").replaceAll("\\s+", " ").trim();
			if (count > 0) sc += " qs-active qs-n" + Math.min(count, 9);
			b.setSclass(sc.trim());
			b.setTooltiptext(count > 0
				? "Quick Find - " + count + (count == 1 ? " filter" : " filters") + " active (Ctrl+Shift+X clears)"
				: "Quick Find: filter this tab (Ctrl+Shift+F)");
		}
	}

	@Override
	public void decorate(Toolbarbutton button) {
		button.setTooltiptext("Quick Find: filter this tab (Ctrl+Shift+F)");
		String sc = button.getSclass() == null ? "" : button.getSclass();
		if (!sc.contains(BUTTON_SCLASS)) button.setSclass((sc + " " + BUTTON_SCLASS).trim());
		BUTTONS.put(button, Boolean.TRUE);
		// Ctrl+Shift+X (see SiftStyle script) sends onQsClear to the visible Quick Find button
		button.addEventListener("onQsClear", e -> {
			IADTabpanel panel = activePanel(ADWindow.findADWindow(button));
			if (panel != null) GridFilter.clearAll(panel);
		});
	}

	/** Font icon, styled by the QuickSift CSS. With font icons off iDempiere uses the PNG image. */
	@Override
	public String getIconSclass() {
		return ICON_SCLASS;
	}
}
