package idempiere.quicksift;

import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.List;

import org.compiere.model.GridField;
import org.compiere.model.GridTab;
import org.compiere.util.DisplayType;
import org.zkoss.zk.ui.util.Clients;

/** Copies grid values as tab-separated text (pastes straight into Excel), with a header line. */
public final class GridCopy {

	static final int MAX_ROWS = 20000;

	private GridCopy() {}

	/** Display text of a stored value (lookups by name, dates in the user's format). */
	static String text(GridField f, Object v) {
		if (v == null) return "";
		int dt = f.getDisplayType();
		String s;
		if (dt == 20 || v instanceof Boolean) {
			s = (Boolean.TRUE.equals(v) || "Y".equals(v)) ? "Y" : "N";
		} else if (f.getLookup() != null && (dt == 17 || dt == 18 || dt == 19 || dt == 30)) {
			String d = null;
			try { d = f.getLookup().getDisplay(v); } catch (Throwable t) { /* ignore */ }
			s = d == null ? v.toString() : d;
		} else if (v instanceof java.util.Date) {
			SimpleDateFormat fmt = null;
			try { fmt = DisplayType.getDateFormat(dt); } catch (Throwable t) { /* ignore */ }
			s = (fmt != null ? fmt : new SimpleDateFormat("dd/MM/yyyy")).format((java.util.Date) v);
		} else if (v instanceof BigDecimal) {
			s = ((BigDecimal) v).toPlainString();
		} else {
			s = v.toString();
		}
		return s.replace('\t', ' ').replace('\r', ' ').replace('\n', ' ');
	}

	static String header(List<GridField> cols) {
		StringBuilder sb = new StringBuilder();
		for (GridField f : cols) {
			if (sb.length() > 0) sb.append('\t');
			String h = f.getHeader();
			sb.append((h == null || h.isEmpty() ? f.getColumnName() : h).replace('\t', ' '));
		}
		return sb.toString();
	}

	static String row(GridTab tab, List<GridField> cols, int r) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < cols.size(); i++) {
			if (i > 0) sb.append('\t');
			sb.append(text(cols.get(i), tab.getValue(r, cols.get(i).getColumnName())));
		}
		return sb.toString();
	}

	/** Header + the given rows. */
	static String rows(GridTab tab, List<GridField> cols, int from, int to) {
		StringBuilder sb = new StringBuilder(header(cols));
		for (int r = from; r < to; r++) sb.append("\r\n").append(row(tab, cols, r));
		return sb.toString();
	}

	/** Sends the text to the browser clipboard; shows a copy box if the browser refuses. */
	static void toClipboard(String text, String done) {
		Clients.evalJavaScript(SCRIPT + "(" + js(text) + "," + js(done) + ");");
	}

	private static final String SCRIPT =
		"(function(t,msg){"
		+ "function note(m){try{zk.Widget.$(document.body);}catch(e){}var d=document.createElement('div');d.textContent=m;"
		+ "d.style.cssText='position:fixed;left:50%;top:18px;transform:translateX(-50%);z-index:99999;background:#1d2d3e;color:#fff;padding:6px 14px;border-radius:6px;font:12px Segoe UI,Arial;box-shadow:0 4px 12px rgba(0,0,0,.3)';"
		+ "document.body.appendChild(d);setTimeout(function(){d.remove();},1800);}"
		+ "function box(){var o=document.createElement('div');o.style.cssText='position:fixed;inset:0;background:rgba(0,0,0,.35);z-index:99999;display:flex;align-items:center;justify-content:center';"
		+ "var p=document.createElement('div');p.style.cssText='background:#fff;border-radius:8px;padding:12px;width:560px;max-width:90vw;font:12px Segoe UI,Arial';"
		+ "p.innerHTML='<div style=\"font-weight:600;margin-bottom:6px\">Press Ctrl+C to copy, then Esc</div>';var a=document.createElement('textarea');a.value=t;a.style.cssText='width:100%;height:220px;font:12px Consolas,monospace';"
		+ "p.appendChild(a);o.appendChild(p);document.body.appendChild(o);a.focus();a.select();"
		+ "function close(){o.remove();document.removeEventListener('keydown',k,true);}function k(e){if(e.key==='Escape'){close();}else if((e.ctrlKey||e.metaKey)&&(e.key==='c'||e.key==='C')){setTimeout(function(){close();note(msg);},50);}}"
		+ "document.addEventListener('keydown',k,true);o.addEventListener('click',function(e){if(e.target===o)close();});}"
		+ "function legacy(){var a=document.createElement('textarea');a.value=t;a.style.cssText='position:fixed;top:0;left:0;opacity:0';document.body.appendChild(a);a.select();"
		+ "var ok=false;try{ok=document.execCommand('copy');}catch(e){}a.remove();return ok;}"
		+ "if(navigator.clipboard&&window.isSecureContext){navigator.clipboard.writeText(t).then(function(){note(msg);},function(){if(legacy())note(msg);else box();});}"
		+ "else if(legacy()){note(msg);}else{box();}})";

	private static String js(String s) {
		StringBuilder sb = new StringBuilder("\"");
		for (char ch : s.toCharArray()) {
			switch (ch) {
				case '"': sb.append("\\\""); break;
				case '\\': sb.append("\\\\"); break;
				case '\n': sb.append("\\n"); break;
				case '\r': sb.append("\\r"); break;
				case '\t': sb.append("\\t"); break;
				default:
					if (ch < 0x20 || ch == '<' || ch == '>' || ch == '&' || ch == '\'' || ch == 0x2028 || ch == 0x2029)
						sb.append(String.format("\\u%04x", (int) ch));
					else sb.append(ch);
			}
		}
		return sb.append('"').toString();
	}
}
