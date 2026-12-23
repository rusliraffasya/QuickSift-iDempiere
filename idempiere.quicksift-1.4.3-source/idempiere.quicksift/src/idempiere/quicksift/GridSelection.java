package idempiere.quicksift;

import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.adempiere.webui.adwindow.GridView;
import org.adempiere.webui.adwindow.IADTabpanel;
import org.compiere.model.GridField;
import org.compiere.model.GridTab;
import org.adempiere.webui.apps.AEnv;
import org.compiere.model.MQuery;
import org.compiere.model.MRole;
import org.compiere.model.MTable;
import org.compiere.util.DB;
import org.compiere.util.Env;
import org.zkoss.zk.ui.Component;
import org.zkoss.zk.ui.util.Clients;
import org.zkoss.zk.ui.HtmlBasedComponent;
import org.zkoss.zul.Cell;
import org.zkoss.zul.Menuitem;
import org.zkoss.zul.Menupopup;
import org.zkoss.zul.Menuseparator;

/** Right-click menu on grid cells: Filter by selection / Exclude selection / Clear filters. */
public final class GridSelection {

	private static final Logger log = Logger.getLogger(GridSelection.class.getName());
	static final String ATTR_POPUP = "qs.selection.popup";
	private static final String ATTR_REF = "qs.selection.ref";
	private static final String ATTR_DETAIL_ITEM = "qs.selection.detail";
	private static final String ROW_INDEX = "grid.row.index";   // GridTabRowRenderer.GRID_ROW_INDEX_ATTR
	private static final String COLUMN_NAME = "columnName";     // GridTabRowRenderer.COLUMN_NAME_ATTR

	private GridSelection() {}

	static final String GRID_SCLASS = "qs-sel-grid";
	static final String EVENT = "onQsCellMenu";

	/**
	 * One menu per grid. The browser script (SiftStyle) catches the right-click on a cell of a grid
	 * marked with GRID_SCLASS and sends onQsCellMenu with the cell uuid; the menu opens at the pointer.
	 * Cells are not touched, so the grid is not re-rendered.
	 */
	static void install(Component grid, GridView gv, IADTabpanel panel) {
		if (grid.getAttribute(ATTR_POPUP) != null || grid.getPage() == null) return;
		Menupopup popup = new Menupopup();
		popup.setSclass("qs-menu");
		Menuitem by = new Menuitem("Filter by selection");
		Menuitem ex = new Menuitem("Exclude selection");
		Menuitem col = new Menuitem("Filter this column...");
		Menuitem detail = new Menuitem("View detail");
		Menuitem cpValue = new Menuitem("Copy value");
		Menuitem cpRow = new Menuitem("Copy row");
		Menuitem clear = new Menuitem("Clear all filters");
		popup.appendChild(by);
		popup.appendChild(ex);
		popup.appendChild(col);
		popup.appendChild(detail);
		popup.appendChild(new Menuseparator());
		popup.appendChild(cpValue);
		popup.appendChild(cpRow);
		popup.appendChild(new Menuseparator());
		popup.appendChild(clear);
		cpValue.addEventListener("onClick", e -> copy(popup, panel, 'v'));
		cpRow.addEventListener("onClick", e -> copy(popup, panel, 'r'));
		popup.setAttribute(ATTR_DETAIL_ITEM, detail);
		by.addEventListener("onClick", e -> apply(popup, panel, false));
		ex.addEventListener("onClick", e -> apply(popup, panel, true));
		col.addEventListener("onClick", e -> filterColumn(popup, panel));
		detail.addEventListener("onClick", e -> viewDetail(popup, panel));
		clear.addEventListener("onClick", e -> GridFilter.clearAll(panel));
		popup.setPage(grid.getPage());
		grid.setAttribute(ATTR_POPUP, popup);

		if (grid instanceof HtmlBasedComponent) {
			HtmlBasedComponent hb = (HtmlBasedComponent) grid;
			String sc = hb.getSclass() == null ? "" : hb.getSclass();
			if (!sc.contains(GRID_SCLASS)) hb.setSclass((sc + " " + GRID_SCLASS).trim());
		}
		grid.addEventListener(EVENT, e -> {
			Object data = e.getData();
			Object uuid = (data instanceof Map) ? ((Map<?, ?>) data).get("cell") : null;
			if (uuid == null || grid.getDesktop() == null) return;
			Component cell = grid.getDesktop().getComponentByUuidIfAny(uuid.toString());
			if (cell == null) return;
			popup.setAttribute(ATTR_REF, cell);
			// "View detail" only for a filled *_ID column (a reference to another record)
			Object item = popup.getAttribute(ATTR_DETAIL_ITEM);
			if (item instanceof Menuitem) {
				Menuitem mi = (Menuitem) item;
				Target t = target(popup, panel);
				boolean ref = t != null && t.field.getColumnName().endsWith("_ID") && t.value != null;
				mi.setVisible(ref);
				if (ref) {
					boolean ok = canView(t);
					mi.setDisabled(!ok);
					mi.setLabel(ok ? "View detail" : "View detail (no access)");
				}
			}
			popup.open(cell, "at_pointer");
		});
	}

	/** The right-clicked cell: its field and stored value. */
	private static final class Target {
		final GridField field;
		final Object value;
		final int row;
		Target(GridField field, Object value, int row) { this.field = field; this.value = value; this.row = row; }
	}

	private static Target target(Menupopup popup, IADTabpanel panel) {
		Object ref = popup.getAttribute(ATTR_REF);
		Component cell = (Component) ref;
		while (cell != null && !(cell instanceof Cell)) cell = cell.getParent();
		if (cell == null) return null;
		Object col = cell.getAttribute(COLUMN_NAME);
		GridTab tab = panel.getGridTab();
		if (col == null || tab == null) return null;
		GridField field = tab.getField(col.toString());
		if (field == null) return null;
		int row = rowIndex(cell.getParent());
		if (row < 0) row = tab.getCurrentRow();
		Object value = row < 0 ? null : tab.getValue(row, field.getColumnName());
		return new Target(field, value, row);
	}

	private static void apply(Menupopup popup, IADTabpanel panel, boolean exclude) {
		try {
			Target t = target(popup, panel);
			if (t == null) return;
			String text = exactText(t.field, t.value);
			if (text == null) return;
			GridFilter.setFilter(panel, t.field, exclude ? "!" + text : text);
		} catch (Throwable ex) {
			log.log(Level.WARNING, "Filter by selection failed", ex);
		}
	}

	/** Opens the Quick Find dialog with the right-clicked column already chosen. */
	private static void filterColumn(Menupopup popup, IADTabpanel panel) {
		try {
			Target t = target(popup, panel);
			GridTab tab = panel.getGridTab();
			if (t == null || tab == null) return;
			if (tab.needSave(true, true)) {
				Clients.showNotification("Save or undo your changes first.", "warning", null, "middle_center", 2500);
				return;
			}
			new QuickFindDialog(tab, panel, t.field).open();
		} catch (Throwable ex) {
			log.log(Level.WARNING, "Filter this column failed", ex);
		}
	}

	/** Opens the referenced record (same as the zoom of a lookup field). */
	private static void viewDetail(Menupopup popup, IADTabpanel panel) {
		try {
			Target t = target(popup, panel);
			if (t == null || t.value == null) return;
			if (!canView(t)) {
				Clients.showNotification("Your role has no access to this record.", "warning", null, "middle_center", 2500);
				return;
			}
			if (t.field.getLookup() != null) {
				AEnv.actionZoom(t.field.getLookup(), t.value);
				return;
			}
			// no lookup: the column name tells the table (C_BPartner_ID -> C_BPartner)
			String col = t.field.getColumnName();
			int tableId = MTable.getTable_ID(col.substring(0, col.length() - 3));
			if (tableId > 0 && t.value instanceof Number) AEnv.zoom(tableId, ((Number) t.value).intValue());
		} catch (Throwable ex) {
			log.log(Level.WARNING, "View detail failed", ex);
			Clients.showNotification("Could not open the record: " + ex.getMessage(), "warning", null, "middle_center", 3000);
		}
	}

	/**
	 * Role check before "View detail": the role must see the referenced record
	 * (client / org / table / record access via MRole.addAccessSQL) and have access to its zoom window.
	 */
	static boolean canView(Target t) {
		try {
			if (!(t.value instanceof Number)) return true; // e.g. list values: iDempiere checks on zoom
			String table = null, key = null;
			if (t.field.getLookup() != null) {
				String c = t.field.getLookup().getColumnName(); // "C_BPartner.C_BPartner_ID"
				if (c != null && c.indexOf('.') > 0) {
					table = c.substring(0, c.indexOf('.'));
					key = c.substring(c.indexOf('.') + 1);
				}
			}
			if (table == null) {
				String col = t.field.getColumnName();
				table = col.substring(0, col.length() - 3);
				key = col;
			}
			int id = ((Number) t.value).intValue();
			MRole role = MRole.getDefault();
			String sql = role.addAccessSQL("SELECT 1 FROM " + table + " WHERE " + table + "." + key + "=?", table, true, false);
			if (DB.getSQLValue(null, sql, id) != 1) return false;
			MQuery q = new MQuery(table);
			q.addRestriction(key, "=", id);
			int windowId = Env.getZoomWindowID(q);
			return windowId > 0 && role.getWindowAccess(windowId) != null;
		} catch (Throwable ex) {
			log.log(Level.FINE, "Access check failed", ex);
			return false;
		}
	}

	/** v = value, r = row (with a header line). */
	private static void copy(Menupopup popup, IADTabpanel panel, char what) {
		try {
			Target t = target(popup, panel);
			GridTab tab = panel.getGridTab();
			if (t == null || tab == null) return;
			List<GridField> cols = GridFilter.gridColumns(panel);
			if (cols.isEmpty()) cols = java.util.Collections.singletonList(t.field);
			int rows = Math.min(tab.getRowCount(), GridCopy.MAX_ROWS);
			String text, msg;
			switch (what) {
				case 'v':
					text = GridCopy.text(t.field, t.value);
					msg = "Value copied";
					break;
				case 'r':
					if (t.row < 0) return;
					text = GridCopy.rows(tab, cols, t.row, t.row + 1);
					msg = "Row copied (with header)";
					break;
				default:
					return;
			}
			if (tab.getRowCount() > GridCopy.MAX_ROWS) msg += " - first " + GridCopy.MAX_ROWS + " only";
			GridCopy.toClipboard(text, msg);
		} catch (Throwable ex) {
			log.log(Level.WARNING, "Copy failed", ex);
		}
	}

	/** Absolute row index, stored by GridTabRowRenderer on the row's selection checkbox. */
	private static int rowIndex(Component row) {
		if (row == null) return -1;
		Integer i = find(row, 0);
		return i == null ? -1 : i;
	}

	private static Integer find(Component c, int depth) {
		Object v = c.getAttribute(ROW_INDEX);
		if (v instanceof Integer) return (Integer) v;
		if (depth > 3) return null;
		List<Component> ch = c.getChildren();
		if (ch == null) return null;
		for (Object o : ch.toArray()) {
			Integer i = find((Component) o, depth + 1);
			if (i != null) return i;
		}
		return null;
	}

	/** The stored value as an exact-match search text. */
	static String exactText(GridField f, Object v) {
		if (v == null) return "\"\"";
		int dt = f.getDisplayType();
		if (dt == 20) return (Boolean.TRUE.equals(v) || "Y".equals(v)) ? "y" : "n";
		if (dt == 17 || dt == 18 || dt == 19 || dt == 30) {
			String d = null;
			try { if (f.getLookup() != null) d = f.getLookup().getDisplay(v); } catch (Throwable t) { /* ignore */ }
			if (d == null || d.isEmpty()) d = v.toString();
			return "=" + quote(d);
		}
		if (v instanceof java.util.Date) return "=" + new SimpleDateFormat("dd/MM/yyyy").format((java.util.Date) v);
		if (v instanceof BigDecimal) return "=" + ((BigDecimal) v).toPlainString();
		if (v instanceof Number) return "=" + v;
		return "=" + quote(v.toString());
	}

	private static String quote(String s) {
		return "\"" + s.replace("\"", "") + "\"";
	}
}
