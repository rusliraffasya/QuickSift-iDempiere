package idempiere.quicksift;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.adempiere.webui.adwindow.GridView;
import org.adempiere.webui.adwindow.IADTabpanel;
import org.compiere.model.GridField;
import org.compiere.model.GridTab;
import org.compiere.model.MLookupFactory;
import org.compiere.model.MQuery;
import org.compiere.util.DisplayType;
import org.compiere.util.Env;
import org.compiere.util.Language;
import org.zkoss.zk.ui.Component;
import org.zkoss.zk.ui.Executions;
import org.zkoss.zk.ui.event.Event;
import org.zkoss.zk.ui.event.Events;
import org.zkoss.zk.ui.util.Clients;
import org.zkoss.zul.Auxhead;
import org.zkoss.zul.Auxheader;
import org.zkoss.zul.Columns;
import org.zkoss.zul.Row;
import org.zkoss.zul.Textbox;
import org.zkoss.zul.Toolbarbutton;

/**
 * Per-column search row above the header of window grids (GridView).
 * Filters run in the database via MQuery + IADTabpanel.query(), so they cover all records.
 * Lookup columns (TableDir / Table / Search / List) are matched on their displayed text.
 */
public final class GridFilter {

	private static final Logger log = Logger.getLogger(GridFilter.class.getName());
	static final String ATTR_FIELD_INDEX = "gridView.gridField.index"; // set by GridView on every Column
	private static final String ATTR_AUXHEAD = "qs.filter.auxhead";
	private static final String ATTR_ORIGINAL = "qs.filter.original";
	private static final String ATTR_HAS_ORIGINAL = "qs.filter.hasOriginal";
	private static final String ATTR_LAST = "qs.filter.last";
	private static final String ATTR_APPLIED = "qs.filter.applied";
	private static final String ATTR_CURRENT_ROWS = "qs.filter.onlyCurrentRows";

	private static final int LIST = 17, TABLE = 18, TABLEDIR = 19, YESNO = 20, SEARCH = 30;
	private static final String ATTR_STATE = "qs.filter.state";
	private static final String ATTR_COLUMNS = "qs.filter.columns";
	private static final String ATTR_BOXES = "qs.filter.boxes";

	/** Filter values of one tab, keyed by column name (shared by the grid search row and Quick Find). */
	static final class State {
		final Map<String, String> cols = new LinkedHashMap<>();
		String all = "";
	}

	static State state(IADTabpanel panel) {
		Object o = panel.getAttribute(ATTR_STATE);
		if (o instanceof State) return (State) o;
		State s = new State();
		panel.setAttribute(ATTR_STATE, s);
		return s;
	}

	/** Fields that can be searched: displayed in form or grid, not buttons / images / binaries. */
	static List<GridField> searchableFields(GridTab tab) {
		List<GridField> list = new ArrayList<>();
		GridField[] fields = tab == null ? null : tab.getFields();
		if (fields == null) return list;
		for (GridField f : fields) {
			if (f == null) continue;
			int dt = f.getDisplayType();
			if (dt == 28 || dt == 32 || dt == 23 || dt == 36 || dt == 53370) continue; // Button, Image, Binary, TextLong, Chart
			boolean shown;
			try { shown = f.isDisplayed() || f.isDisplayedGrid(); } catch (Throwable t) { shown = true; }
			if (shown) list.add(f);
		}
		return list;
	}

	private GridFilter() {}

	/** Called for every newly attached component. */
	static void scan(Component comp, int depth) {
		if (comp == null || depth > 40) return;
		if (comp instanceof Columns) {
			schedule((Columns) comp);
			return;
		}
		if (comp instanceof Row) return; // rows: nothing to do (and nothing to scan)
		String cn = comp.getClass().getName();
		if (!(cn.startsWith("org.adempiere.webui") || cn.startsWith("org.zkoss.zul."))) return;
		List<Component> children = comp.getChildren();
		if (children == null) return;
		for (Object c : children.toArray()) scan((Component) c, depth + 1);
	}

	private static final String EVT = "onQsFilterInstall";
	private static final String ATTR_SCHEDULED = "qs.filter.scheduled";

	/**
	 * GridView attaches Columns to the grid first and adds the field columns afterwards.
	 * So the search row is installed by an event processed after all columns exist.
	 */
	private static void schedule(Columns columns) {
		if (columns.getAttribute(ATTR_SCHEDULED) != null) return;
		columns.setAttribute(ATTR_SCHEDULED, Boolean.TRUE);
		if (Executions.getCurrent() == null) { install(columns); return; }
		columns.addEventListener(EVT, e -> install(columns));
		Events.postEvent(new Event(EVT, columns));
	}

	private static void install(Columns columns) {
		try {
			Component grid = columns.getParent();
			if (grid == null) return;
			GridView gv = null;
			IADTabpanel panel = null;
			for (Component p = grid.getParent(); p != null; p = p.getParent()) {
				if (gv == null && p instanceof GridView) gv = (GridView) p;
				if (p instanceof IADTabpanel) { panel = (IADTabpanel) p; break; }
			}
			if (gv == null || panel == null || panel.getGridView() != gv) return;
			try {
				if (!Settings.detailTabs() && panel.getGridTab() != null
						&& panel.getGridTab().getTabLevel() > 0) return;
			} catch (Throwable t) { /* ignore */ }

			// remove an old search row (e.g. after column customization)
			Object old = grid.getAttribute(ATTR_AUXHEAD);
			if (old instanceof Auxhead) ((Auxhead) old).detach();

			final GridView gridView = gv;
			final IADTabpanel tabpanel = panel;
			final Map<Integer, Textbox> boxes = new LinkedHashMap<>();
			Auxhead aux = new Auxhead();
			aux.setSclass("qs-filter-row");

			boolean first = true;
			for (Object o : columns.getChildren().toArray()) {
				Component col = (Component) o;
				Auxheader h = new Auxheader();
				h.setSclass("qs-filter-cell");
				Object idx = col.getAttribute(ATTR_FIELD_INDEX);
				if (idx instanceof Integer) {
					Textbox tb = new Textbox();
					tb.setHflex("1");
					tb.setSclass("qs-filter-input");
					tb.setPlaceholder("Search...");
					tb.setTooltiptext(FilterSyntax.HELP);
					tb.addEventListener("onOK", e -> apply(tabpanel, gridView, boxes));
					if (Settings.searchOnLeave())
						tb.addEventListener("onChange", e -> apply(tabpanel, gridView, boxes));
					boxes.put((Integer) idx, tb);
					GridField[] gf = gv.getFields();
					int ii = (Integer) idx;
					if (gf != null && ii >= 0 && ii < gf.length) {
						String pre = state(panel).cols.get(gf[ii].getColumnName());
						if (pre != null) tb.setValue(pre);
					}
					h.appendChild(tb);
				} else if (first) {
					Toolbarbutton clear = new Toolbarbutton("\u2715");
					clear.setSclass("qs-filter-clear");
					clear.setTooltiptext("Clear all filters");
					clear.addEventListener("onClick", e -> {
						for (Textbox tb : boxes.values()) tb.setValue("");
						state(tabpanel).all = "";
						apply(tabpanel, gridView, boxes);
					});
					h.appendChild(clear);
				}
				first = false;
				aux.appendChild(h);
			}
			if (boxes.isEmpty()) { columns.setAttribute(ATTR_SCHEDULED, null); return; }
			List<GridField> ordered = new ArrayList<>();
			GridField[] gfs = gv.getFields();
			for (Integer ii : boxes.keySet()) if (gfs != null && ii >= 0 && ii < gfs.length) ordered.add(gfs[ii]);
			panel.setAttribute(ATTR_COLUMNS, ordered);

			if (Settings.gridSearch()) {
				// below the column headers, above the data rows
				Component next = columns.getNextSibling();
				if (next != null) grid.insertBefore(aux, next);
				else grid.appendChild(aux);
				grid.setAttribute(ATTR_AUXHEAD, aux);
				panel.setAttribute(ATTR_BOXES, boxes);
			}

			if (Settings.contextMenu()) GridSelection.install(grid, gridView, tabpanel);
			if (Settings.totals()) {
				List<Component> cols = new ArrayList<>();
				for (Object o : columns.getChildren().toArray()) cols.add((Component) o);
				GridTotals.install(grid, cols, gridView, tabpanel);
			}
		} catch (Throwable t) {
			log.log(Level.WARNING, "Could not install grid filter", t);
		}
	}

	/** Reads the grid search row into the tab state and runs the filter. */
	private static void apply(IADTabpanel panel, GridView gv, Map<Integer, Textbox> boxes) {
		GridField[] fields = gv.getFields();
		if (fields == null) return;
		State st = state(panel);
		for (Map.Entry<Integer, Textbox> e : boxes.entrySet()) {
			int i = e.getKey();
			if (i < 0 || i >= fields.length) continue;
			String v = e.getValue().getValue();
			if (v == null || v.trim().isEmpty()) st.cols.remove(fields[i].getColumnName());
			else st.cols.put(fields[i].getColumnName(), v.trim());
		}
		run(panel, st);
	}

	/**
	 * Quick Find entry point: field = null searches all columns.
	 * Updates the grid search row (when present) and runs the filter.
	 */
	@SuppressWarnings("unchecked")
	static void setFilter(IADTabpanel panel, GridField field, String value) {
		State st = state(panel);
		String v = value == null ? "" : value.trim();
		if (field == null) st.all = v;
		else if (v.isEmpty()) st.cols.remove(field.getColumnName());
		else st.cols.put(field.getColumnName(), v);
		Object o = panel.getAttribute(ATTR_BOXES);
		GridView gv = panel.getGridView();
		if (o instanceof Map && gv != null && gv.getFields() != null) {
			GridField[] fields = gv.getFields();
			for (Map.Entry<Integer, Textbox> e : ((Map<Integer, Textbox>) o).entrySet()) {
				int i = e.getKey();
				if (i < 0 || i >= fields.length) continue;
				String cur = st.cols.get(fields[i].getColumnName());
				e.getValue().setValue(cur == null ? "" : cur);
			}
		}
		run(panel, st);
	}

	/** Grid columns (fields) in display order, as installed on the panel. */
	@SuppressWarnings("unchecked")
	static List<GridField> gridColumns(IADTabpanel panel) {
		Object o = panel.getAttribute(ATTR_COLUMNS);
		return o instanceof List ? new ArrayList<>((List<GridField>) o) : new ArrayList<>();
	}

	/** Number of active filters (columns + all-columns term). */
	static int activeCount(State st) {
		return st.cols.size() + (st.all != null && !st.all.isEmpty() ? 1 : 0);
	}

	/** Replaces all filters of the tab with a saved set (favorites). */
	static void applyState(IADTabpanel panel, State saved) {
		State st = state(panel);
		st.cols.clear();
		st.cols.putAll(saved.cols);
		st.all = "";
		setFilter(panel, null, saved.all == null ? "" : saved.all);
	}

	/** Copy of the current filters (for saving as a favorite). */
	static State copy(IADTabpanel panel) {
		State st = state(panel), c = new State();
		c.cols.putAll(st.cols);
		c.all = st.all;
		return c;
	}

	/** Clears every filter of the tab (row boxes, all-columns term). */
	static void clearAll(IADTabpanel panel) {
		State st = state(panel);
		st.cols.clear();
		st.all = "";
		setFilter(panel, null, "");
	}

	private static void run(IADTabpanel panel, State st) {
		try {
			GridTab tab = panel.getGridTab();
			if (tab == null) return;
			String table = tab.getTableName();

			StringBuilder key = new StringBuilder();
			List<String> where = new ArrayList<>();
			for (Map.Entry<String, String> e : st.cols.entrySet()) {
				GridField f = tab.getField(e.getKey());
				if (f == null) continue;
				key.append(e.getKey()).append('=').append(e.getValue()).append('\u0001');
				String w = condition(f, table, e.getValue());
				if (w != null) where.add(w);
			}
			if (st.all != null && !st.all.isEmpty()) {
				key.append("*=").append(st.all);
				StringBuilder or = new StringBuilder();
				for (GridField f : searchableFields(tab)) {
					String w = condition(f, table, st.all);
					if (w == null) continue;
					if (or.length() > 0) or.append(" OR ");
					or.append('(').append(w).append(')');
				}
				where.add(or.length() > 0 ? "(" + or + ")" : "1=0");
			}
			// Keep the window's own state: the query that was active before our filter (tab where clause,
			// Find, zoom, default query) and the "only current rows" mode. Captured again when someone
			// else changed the query since our last run (Find, zoom, refresh).
			MQuery currentQuery = tab.getQuery();
			boolean foreign = panel.getAttribute(ATTR_HAS_ORIGINAL) == null
				|| currentQuery != panel.getAttribute(ATTR_APPLIED);
			if (foreign) {
				panel.setAttribute(ATTR_ORIGINAL, currentQuery == null ? null : currentQuery.deepCopy());
				panel.setAttribute(ATTR_CURRENT_ROWS, Boolean.valueOf(tab.isOnlyCurrentRows()));
				panel.setAttribute(ATTR_HAS_ORIGINAL, Boolean.TRUE);
				panel.setAttribute(ATTR_LAST, null);
			}
			Object last = panel.getAttribute(ATTR_LAST);
			if (key.toString().equals(last)) return; // nothing changed
			panel.setAttribute(ATTR_LAST, key.toString());

			Object o = panel.getAttribute(ATTR_ORIGINAL);
			MQuery q = (o instanceof MQuery) ? ((MQuery) o).deepCopy() : new MQuery(table);
			for (String w : where) q.addRestriction(w);
			tab.setQuery(q);
			panel.setAttribute(ATTR_APPLIED, q);
			boolean onlyCurrentRows = Boolean.TRUE.equals(panel.getAttribute(ATTR_CURRENT_ROWS));
			panel.query(onlyCurrentRows, 0, tab.getMaxQueryRecords());
			QuickFindAction.updateBadge(panel, activeCount(st));
		} catch (Throwable t) {
			log.log(Level.WARNING, "Grid filter failed", t);
			Clients.showNotification("Filter failed: " + t.getMessage(), "warning", null, "middle_center", 3000);
		}
	}

	/** SQL condition for one column (see {@link FilterSyntax} for the query syntax). Values are always escaped. */
	static String condition(GridField f, String table, String value) {
		String colName = f.getColumnName();
		String col = f.isVirtualColumn() ? "(" + f.getColumnSQL(false) + ")" : table + "." + colName;
		int dt = f.getDisplayType();
		int ref = f.getAD_Reference_Value_ID();
		java.time.LocalDate today = java.time.LocalDate.now();

		if (dt == YESNO) return FilterSyntax.build(FilterSyntax.Kind.YESNO, col, value, today);

		// lookups are searched on the displayed text
		String embed = null;
		try {
			Language lang = Env.getLanguage(Env.getCtx());
			if (dt == LIST && ref > 0) {
				embed = MLookupFactory.getLookup_ListEmbed(lang, ref, col);
			} else if (!f.isVirtualColumn() && (dt == TABLEDIR || (dt == SEARCH && ref <= 0))) {
				embed = MLookupFactory.getLookup_TableDirEmbed(lang, colName, table);
			} else if (!f.isVirtualColumn() && (dt == TABLE || (dt == SEARCH && ref > 0))) {
				embed = MLookupFactory.getLookup_TableEmbed(lang, colName, table, ref);
			}
		} catch (Throwable t) {
			embed = null;
		}
		if (embed != null && !embed.trim().isEmpty())
			return FilterSyntax.build(FilterSyntax.Kind.TEXT, "(" + embed + ")", value, today);
		if (dt == TABLEDIR || dt == TABLE || dt == SEARCH) return null; // lookup without display text

		if (DisplayType.isNumeric(dt) || dt == 11 || dt == 12 || dt == 13 || dt == 22 || dt == 29 || dt == 37)
			return FilterSyntax.build(FilterSyntax.Kind.NUMBER, col, value, today);
		if (DisplayType.isDate(dt) || dt == 15 || dt == 16)
			return FilterSyntax.build(FilterSyntax.Kind.DATE, col, value, today);
		return FilterSyntax.build(FilterSyntax.Kind.TEXT, col, value, today);
	}
}
