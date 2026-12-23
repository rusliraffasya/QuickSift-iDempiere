package idempiere.quicksift;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.zkoss.zk.ui.Desktop;
import org.zkoss.zk.ui.Page;
import org.zkoss.zul.Script;
import org.zkoss.zul.Style;

/** Adds the QuickSift stylesheet (search row, dialog, icon) to a ZK desktop. */
public final class SiftStyle {

	static final String ATTR = "idempiere.quicksift.style";
	private static String css;

	/** Right-click on a cell of a QuickSift grid: send the cell uuid to the grid (one listener for the page). */
	static final String CELL_MENU =
		"if(!window.__quickSiftMenu){window.__quickSiftMenu=1;"
		+ "document.addEventListener('contextmenu',function(e){"
		+ "if(!window.zk||!zk.Widget)return;var w=zk.Widget.$(e.target),cell=null,grid=null;"
		+ "for(var p=w;p;p=p.parent){var n=p.widgetName;if(!cell&&n==='cell')cell=p;"
		+ "if(n==='grid'){grid=p;break;}if(n==='window'||n==='tabpanel')break;}"
		+ "if(!cell||!grid||!grid.$n()||(' '+grid.$n().className+' ').indexOf(' qs-sel-grid ')<0)return;"
		+ "if(e.target.closest&&e.target.closest('input,textarea'))return;"
		+ "e.preventDefault();zAu.send(new zk.Event(grid,'onQsCellMenu',{cell:cell.uuid},{toServer:true}));"
		+ "},true);}";

	/** Ctrl+Shift+F = click the visible Quick Find button; Ctrl+Shift+X = clear the filters of that window. */
	static final String SHORTCUTS =
		"if(!window.__quickSiftKeys){window.__quickSiftKeys=1;"
		+ "document.addEventListener('keydown',function(e){"
		+ "if(!e.ctrlKey||!e.shiftKey||e.altKey)return;var k=(e.key||'').toLowerCase();if(k!=='f'&&k!=='x')return;"
		+ "var bs=[].slice.call(document.querySelectorAll('.qs-quickfind-btn')).filter(function(b){return b.offsetParent!==null;});"
		+ "if(!bs.length)return;var b=bs[bs.length-1];e.preventDefault();e.stopPropagation();"
		+ "if(k==='f'){b.click();}else{var w=zk.Widget.$(b);if(w)zAu.send(new zk.Event(w,'onQsClear',null,{toServer:true}));}"
		+ "},true);}";

	private SiftStyle() {}

	static synchronized String css() {
		if (css == null) {
			try (InputStream in = SiftStyle.class.getResourceAsStream("/css/quicksift.css")) {
				css = in == null ? "" : new String(in.readAllBytes(), StandardCharsets.UTF_8);
			} catch (IOException e) {
				css = "";
			}
		}
		return css;
	}

	static boolean isAttached(Desktop desktop) {
		Object o = desktop.getAttribute(ATTR);
		return o instanceof Style && ((Style) o).getPage() != null;
	}

	static void attach(Desktop desktop, Page page) {
		if (desktop == null || page == null || isAttached(desktop)) return;
		Style style = new Style();
		style.setContent(css());
		style.setPage(page);
		desktop.setAttribute(ATTR, style);
		String js = (Settings.shortcuts() ? SHORTCUTS : "") + (Settings.contextMenu() ? CELL_MENU : "");
		if (!js.isEmpty()) {
			Script script = new Script();
			script.setContent(js);
			script.setPage(page);
		}
	}
}
