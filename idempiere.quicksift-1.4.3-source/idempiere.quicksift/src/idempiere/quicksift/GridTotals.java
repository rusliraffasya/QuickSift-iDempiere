package idempiere.quicksift;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.adempiere.webui.adwindow.GridView;
import org.adempiere.webui.adwindow.IADTabpanel;
import org.compiere.model.DataStatusEvent;
import org.compiere.model.DataStatusListener;
import org.compiere.model.GridField;
import org.compiere.model.GridTab;
import org.compiere.model.MQuery;
import org.compiere.util.DisplayType;
import org.zkoss.zk.ui.Component;
import org.zkoss.zk.ui.Execution;
import org.zkoss.zk.ui.Executions;
import org.zkoss.zul.Foot;
import org.zkoss.zul.Footer;

/** Footer below the grid: number of records and totals of amount / quantity columns. */
public final class GridTotals {

	private static final Logger log = Logger.getLogger(GridTotals.class.getName());
	private static final String ATTR_FOOT = "qs.totals.foot";
	private static final String ATTR_LISTENER = "qs.totals.listener";
	private static final int MAX_ROWS = 20000;
	private static final int AMOUNT = 12, QUANTITY = 29, COSTPRICE = 37;

	private GridTotals() {}

	private static final class Slot {
		final Footer footer;
		final GridField field; // null = record count
		Slot(Footer footer, GridField field) { this.footer = footer; this.field = field; }
	}

	private static final class Model {
		final List<Slot> slots = new ArrayList<>();
		int lastRows = -1;
		MQuery lastQuery;
	}

	static void install(Component grid, List<Component> columns, GridView gv, IADTabpanel panel) {
		Object old = grid.getAttribute(ATTR_FOOT);
		if (old instanceof Foot) ((Foot) old).detach();
		GridField[] fields = gv.getFields();
		if (fields == null) return;
		Foot foot = new Foot();
		foot.setSclass("qs-foot");
		Model model = new Model();
		boolean countPlaced = false;
		boolean anyTotal = false;
		for (Component col : columns) {
			Footer f = new Footer();
			Object idx = col.getAttribute(GridFilter.ATTR_FIELD_INDEX);
			GridField field = null;
			if (idx instanceof Integer && (Integer) idx >= 0 && (Integer) idx < fields.length) field = fields[(Integer) idx];
			if (field != null && isTotal(field)) {
				model.slots.add(new Slot(f, field));
				anyTotal = true;
			} else if (field != null && !countPlaced) {
				f.setSclass("qs-count");
				model.slots.add(new Slot(f, null));
				countPlaced = true;
			}
			foot.appendChild(f);
		}
		if (!countPlaced && !anyTotal) return;
		grid.appendChild(foot);
		grid.setAttribute(ATTR_FOOT, foot);
		foot.setAttribute("qs.model", model);
		final Foot theFoot = foot;
		GridTab tab = panel.getGridTab();
		if (tab != null && panel.getAttribute(ATTR_LISTENER) == null) {
			panel.setAttribute(ATTR_LISTENER, Boolean.TRUE);
			final java.lang.ref.WeakReference<Component> gridRef = new java.lang.ref.WeakReference<>(grid);
			tab.addDataStatusListener(new DataStatusListener() {
				@Override
				public void dataStatusChanged(DataStatusEvent e) {
					Component g = gridRef.get();
					if (g == null) return;
					Object f = g.getAttribute(ATTR_FOOT);
					if (f instanceof Foot) update((Foot) f, tab, e);
				}
			});
		}
		update(theFoot, tab, null);
	}

	private static boolean isTotal(GridField f) {
		int dt = f.getDisplayType();
		return dt == AMOUNT || dt == QUANTITY || dt == COSTPRICE;
	}

	static void update(Foot foot, GridTab tab, DataStatusEvent e) {
		try {
			Execution exec = Executions.getCurrent();
			if (exec == null || foot.getDesktop() == null || exec.getDesktop() != foot.getDesktop()) return;
			Object m = foot.getAttribute("qs.model");
			if (!(m instanceof Model) || tab == null) return;
			Model model = (Model) m;
			int rows = tab.getRowCount();
			String msg = e == null ? null : e.getAD_Message();
			boolean saved = msg != null && (msg.contains("Saved") || msg.contains("Deleted") || msg.contains("Refresh"));
			if (e != null && rows == model.lastRows && tab.getQuery() == model.lastQuery && !saved) return;
			model.lastRows = rows;
			model.lastQuery = tab.getQuery();

			for (Slot s : model.slots) {
				if (s.field == null) {
					s.footer.setLabel(rows == 1 ? "1 record" : rows + " records");
					continue;
				}
				if (rows > MAX_ROWS) {
					s.footer.setLabel("");
					continue;
				}
				BigDecimal sum = BigDecimal.ZERO;
				for (int r = 0; r < rows; r++) {
					Object v = tab.getValue(r, s.field.getColumnName());
					if (v instanceof BigDecimal) sum = sum.add((BigDecimal) v);
					else if (v instanceof Number) sum = sum.add(new BigDecimal(v.toString()));
				}
				DecimalFormat fmt = null;
				try { fmt = DisplayType.getNumberFormat(s.field.getDisplayType()); } catch (Throwable t) { /* ignore */ }
				s.footer.setLabel("\u03A3 " + (fmt != null ? fmt.format(sum) : sum.toPlainString()));
			}
		} catch (Throwable t) {
			log.log(Level.FINE, "Totals update failed", t);
		}
	}
}
