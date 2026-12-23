package idempiere.quicksift;

import java.util.logging.Level;
import java.util.logging.Logger;

import org.zkoss.zk.ui.Component;
import org.zkoss.zk.ui.Desktop;
import org.zkoss.zk.ui.Page;
import org.zkoss.zk.ui.ShadowElement;
import org.zkoss.zk.ui.util.UiLifeCycle;
import org.zkoss.zul.Style;

/** ZK listener: adds the QuickSift CSS to every page and the search row to every window grid. */
public class SiftLifeCycle implements UiLifeCycle {

	private static final Logger log = Logger.getLogger(SiftLifeCycle.class.getName());

	@Override
	public void afterPageAttached(Page page, Desktop desktop) {
		try {
			SiftStyle.attach(desktop, page);
		} catch (Throwable t) {
			log.log(Level.FINE, "QuickSift style failed", t);
		}
	}

	@Override
	public void afterComponentAttached(Component comp, Page page) {
		try {
			// Change role / logout removes all root components (including our <style>): attach it again.
			if (comp.getParent() == null && !(comp instanceof Style) && page != null && page.getDesktop() != null)
				SiftStyle.attach(page.getDesktop(), page);
			if (Settings.gridSearch() || Settings.contextMenu() || Settings.totals()) GridFilter.scan(comp, 0);
		} catch (Throwable t) {
			log.log(Level.FINE, "QuickSift lifecycle failed", t);
		}
	}

	@Override public void afterComponentDetached(Component comp, Page prevpage) {}
	@Override public void afterComponentMoved(Component parent, Component child, Component prevparent) {}
	@Override public void afterPageDetached(Page page, Desktop prevdesktop) {}
	@Override public void afterShadowAttached(ShadowElement shadow, Component host) {}
	@Override public void afterShadowDetached(ShadowElement shadow, Component prevhost) {}
}
