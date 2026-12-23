package idempiere.quicksift;

import java.util.List;
import java.util.Map;

import org.adempiere.webui.adwindow.IADTabpanel;
import org.adempiere.webui.apps.AEnv;
import org.adempiere.webui.component.Window;
import org.compiere.model.GridField;
import org.compiere.model.GridTab;
import org.compiere.util.Env;
import org.zkoss.zk.ui.util.Clients;
import org.zkoss.zul.Button;
import org.zkoss.zul.Div;
import org.zkoss.zul.Hlayout;
import org.zkoss.zul.Label;
import org.zkoss.zul.Listbox;
import org.zkoss.zul.Listitem;
import org.zkoss.zul.Textbox;
import org.zkoss.zul.Vlayout;

/**
 * Small dialog: pick "All columns" or one column, type a value, Enter = filter the window.
 * No result list: the filter goes straight to the tab (same filter as the grid search row).
 */
public class QuickFindDialog extends Window {

	private static final long serialVersionUID = 1L;

	private final GridTab tab;
	private final IADTabpanel panel;
	private final List<GridField> fields;

	private Listbox columnBox;
	private Textbox search;
	private Listbox favBox;
	private Textbox favName;

	private final GridField preselect;

	public QuickFindDialog(GridTab tab, IADTabpanel panel) {
		this(tab, panel, null);
	}

	/** @param preselect column to choose in "Search in" (null = All columns) */
	public QuickFindDialog(GridTab tab, IADTabpanel panel, GridField preselect) {
		this.tab = tab;
		this.panel = panel;
		this.fields = GridFilter.searchableFields(tab);
		if (preselect != null && !fields.contains(preselect)) fields.add(0, preselect);
		this.preselect = preselect;
	}

	public void open() {
		buildUI();
		setAttribute("mode", "highlighted"); // iDempiere dialogs use "highlighted" (modal look, no event-thread suspend)
		AEnv.showCenterScreen(this);
		search.focus();
	}

	private void buildUI() {
		setTitle(preselect == null ? "Quick Find - " + tab.getName()
			: "Filter " + (preselect.getHeader() == null ? preselect.getColumnName() : preselect.getHeader()) + " - " + tab.getName());
		setClosable(true);
		setSclass("qs-qf");
		setWidth("460px");
		addEventListener("onCancel", e -> detach());

		Vlayout v = new Vlayout();
		v.setSpacing("10px");
		v.setStyle("padding:12px;");
		appendChild(v);

		Hlayout bar = new Hlayout();
		bar.setSpacing("6px");
		bar.setValign("middle");
		columnBox = new Listbox();
		columnBox.setMold("select");
		columnBox.setWidth("170px");
		columnBox.appendItem("All columns", "-1");
		for (int i = 0; i < fields.size(); i++) {
			String h = fields.get(i).getHeader();
			columnBox.appendItem(h == null || h.isEmpty() ? fields.get(i).getColumnName() : h, String.valueOf(i));
		}
		columnBox.setSelectedIndex(preselect == null ? 0 : fields.indexOf(preselect) + 1);
		columnBox.addEventListener("onSelect", e -> { prefill(); search.focus(); });
		bar.appendChild(columnBox);

		search = new Textbox();
		search.setHflex("1");
		search.setPlaceholder("Type a value and press Enter");
		search.setSclass("qs-qf-search");
		search.addEventListener("onOK", e -> find());
		bar.appendChild(search);
		v.appendChild(bar);

		// --- favorites
		Hlayout fav = new Hlayout();
		fav.setSpacing("6px");
		fav.setValign("middle");
		Label fl = new Label("Favorites:");
		fl.setStyle("display:inline-block;width:70px;");
		fav.appendChild(fl);
		favBox = new Listbox();
		favBox.setMold("select");
		favBox.setHflex("1");
		fav.appendChild(favBox);
		Button favApply = new Button("Apply");
		favApply.addEventListener("onClick", e -> applyFavorite());
		fav.appendChild(favApply);
		Button favDelete = new Button("Delete");
		favDelete.addEventListener("onClick", e -> deleteFavorite());
		fav.appendChild(favDelete);
		v.appendChild(fav);

		Hlayout save = new Hlayout();
		save.setSpacing("6px");
		save.setValign("middle");
		Label sl = new Label("Save as:");
		sl.setStyle("display:inline-block;width:70px;");
		save.appendChild(sl);
		favName = new Textbox();
		favName.setHflex("1");
		favName.setPlaceholder("Name for the current filters");
		favName.addEventListener("onOK", e -> saveFavorite());
		save.appendChild(favName);
		Button favSave = new Button("Save");
		favSave.addEventListener("onClick", e -> saveFavorite());
		save.appendChild(favSave);
		v.appendChild(save);
		loadFavorites();

		Hlayout foot = new Hlayout();
		foot.setValign("middle");
		foot.setHflex("1");
		Button clear = new Button("Clear Filters");
		clear.addEventListener("onClick", e -> { GridFilter.clearAll(panel); detach(); });
		foot.appendChild(clear);
		Div spacer = new Div();
		spacer.setHflex("1");
		foot.appendChild(spacer);
		Button cancel = new Button("Cancel");
		cancel.addEventListener("onClick", e -> detach());
		foot.appendChild(cancel);
		Button ok = new Button("Find");
		ok.setSclass("btn-ok");
		ok.addEventListener("onClick", e -> find());
		foot.appendChild(ok);
		v.appendChild(foot);

		search.setTooltiptext(FilterSyntax.HELP);
		Label hint = new Label("Syntax: " + FilterSyntax.HELP + ". All columns = a match in any column; "
			+ "a single column also fills the grid search row. Ctrl+Shift+F opens this dialog, Ctrl+Shift+X clears.");
		hint.setSclass("qs-qf-hint");
		v.appendChild(hint);
		prefill();
	}

	private GridField selectedField() {
		Listitem it = columnBox.getSelectedItem();
		if (it == null || it.getValue() == null) return null;
		int i;
		try { i = Integer.parseInt(it.getValue().toString()); } catch (NumberFormatException e) { return null; }
		return (i >= 0 && i < fields.size()) ? fields.get(i) : null;
	}

	/** Show the value already filtered for the chosen column. */
	private void prefill() {
		GridFilter.State st = GridFilter.state(panel);
		GridField f = selectedField();
		String v = f == null ? st.all : st.cols.get(f.getColumnName());
		search.setValue(v == null ? "" : v);
	}

	private void find() {
		GridField f = selectedField();
		String v = search.getValue();
		detach();
		GridFilter.setFilter(panel, f, v);
	}

	// ------------------------------------------------------------- favorites
	private int userId() { return Env.getAD_User_ID(Env.getCtx()); }

	private void loadFavorites() {
		favBox.getItems().clear();
		favBox.appendItem("(choose a saved filter)", "");
		for (String name : Favorites.list(userId(), tab.getAD_Tab_ID()).keySet()) favBox.appendItem(name, name);
		favBox.setSelectedIndex(0);
	}

	private String selectedFavorite() {
		Listitem it = favBox.getSelectedItem();
		Object v = it == null ? null : it.getValue();
		return v == null || v.toString().isEmpty() ? null : v.toString();
	}

	private void applyFavorite() {
		String name = selectedFavorite();
		if (name == null) return;
		Map<String, GridFilter.State> all = Favorites.list(userId(), tab.getAD_Tab_ID());
		GridFilter.State st = all.get(name);
		if (st == null) return;
		detach();
		GridFilter.applyState(panel, st);
	}

	private void deleteFavorite() {
		String name = selectedFavorite();
		if (name == null) return;
		try {
			Favorites.delete(userId(), tab.getAD_Tab_ID(), name);
			loadFavorites();
		} catch (Exception ex) {
			Clients.showNotification("Could not delete: " + ex.getMessage(), "error", this, "middle_center", 3000);
		}
	}

	private void saveFavorite() {
		String name = favName.getValue() == null ? "" : favName.getValue().trim().replace("|", "/");
		if (name.isEmpty()) {
			Clients.showNotification("Type a name first.", "warning", favName, "end_center", 2000);
			return;
		}
		// include a value typed here but not applied yet
		String typed = search.getValue();
		if (typed != null && !typed.trim().isEmpty()) GridFilter.setFilter(panel, selectedField(), typed);
		GridFilter.State st = GridFilter.copy(panel);
		if (GridFilter.activeCount(st) == 0) {
			Clients.showNotification("There are no active filters to save.", "warning", favName, "end_center", 2500);
			return;
		}
		try {
			Favorites.save(userId(), tab.getAD_Tab_ID(), name, st);
			favName.setValue("");
			loadFavorites();
			Clients.showNotification("Saved \"" + name + "\"", "info", favName, "end_center", 1500);
		} catch (Exception ex) {
			Clients.showNotification("Could not save: " + ex.getMessage(), "error", this, "middle_center", 3000);
		}
	}
}
